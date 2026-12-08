package com.routinefit.server.sync.web

import com.routinefit.server.account.web.createAnonymous
import com.routinefit.server.account.web.json
import com.routinefit.server.support.IntegrationTest
import com.routinefit.server.support.MutableClock
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.http.HttpHeaders
import org.springframework.jdbc.core.simple.JdbcClient
import org.springframework.test.web.servlet.client.RestTestClient
import java.util.UUID

class SyncValidationApiTest(
    @Autowired private val client: RestTestClient,
    @Autowired private val jdbc: JdbcClient,
) : IntegrationTest() {
    @Test
    fun `목표 횟수가 1부터 20 밖이면 그 루틴만 INVALID다`() {
        assertOnlyRoutineInvalid { id -> routineJson(id, targetCount = 0) }
        assertOnlyRoutineInvalid { id -> routineJson(id, targetCount = 21) }
        assertOnlyRoutineInvalid { id -> routineJson(id, targetCount = "3") }
        assertOnlyRoutineInvalid { id -> routineJson(id, originalTargetCount = 21) }
    }

    @Test
    fun `완료 방식이 manual이 아니면 그 루틴만 INVALID다`() {
        assertOnlyRoutineInvalid { id -> routineJson(id, completionMethod = "auto") }
    }

    @Test
    fun `이름이 비었거나 공백뿐이거나 200자를 넘으면 그 루틴만 INVALID다`() {
        assertOnlyRoutineInvalid { id -> routineJson(id, name = "") }
        assertOnlyRoutineInvalid { id -> routineJson(id, name = "   ") }
        assertOnlyRoutineInvalid { id -> routineJson(id, name = "가".repeat(201)) }
        assertOnlyRoutineInvalid { id -> routineJson(id, name = "물\u0000마시기") }
        assertOnlyRoutineInvalid { id -> routineJson(id, shortName = " ") }
        assertOnlyRoutineInvalid { id -> routineJson(id, originalName = "") }
    }

    @Test
    fun `이름의 앞뒤 공백은 자르지 않고 그대로 저장한다`() {
        val issued = client.createAnonymous()
        val id = UUID.randomUUID().toString()

        client.push(issued.accessToken, pushJson(routines = listOf(routineJson(id, name = " 물 마시기 "))))

        assertThat(routineRow(jdbc, id)!!.name).isEqualTo(" 물 마시기 ")
    }

    @Test
    fun `형식이 틀린 id는 그 루틴만 INVALID이고 보낸 값을 돌려준다`() {
        val issued = client.createAnonymous()
        val good = UUID.randomUUID().toString()

        val response = client.push(issued.accessToken, pushJson(routines = listOf(routineJson("1-1-1-1-1"), routineJson(good))))

        assertThat(response.body).isEqualTo(
            json("""{"version":1,"rejected":[{"type":"routine","id":"1-1-1-1-1","reason":"INVALID"}],"records":[]}"""),
        )
        assertThat(routineRow(jdbc, good)).isNotNull()
    }

    @Test
    fun `삭제 표시와 삭제일이 맞지 않으면 그 루틴만 INVALID다`() {
        assertOnlyRoutineInvalid { id -> routineJson(id, deleted = true) }
        assertOnlyRoutineInvalid { id -> routineJson(id, deleted = false, deletedOn = TODAY) }
        assertOnlyRoutineInvalid { id -> routineJson(id, deleted = true, deletedOn = "2023-11-1") }
        assertOnlyRoutineInvalid { id -> routineJson(id, deleted = true, deletedOn = "1999-12-31") }
    }

    @Test
    fun `수정 시각이 오프셋 없거나 2000년보다 이르거나 9999년보다 늦으면 그 루틴만 INVALID다`() {
        assertOnlyRoutineInvalid { id -> routineJson(id, clientUpdatedAt = "2023-11-14T21:00:00") }
        assertOnlyRoutineInvalid { id -> routineJson(id, clientUpdatedAt = "1999-12-31T23:59:59Z") }
        assertOnlyRoutineInvalid { id -> routineJson(id, clientUpdatedAt = "+10000-01-01T00:00:00Z") }
        // 기기 시계가 느려 보정 값이 양수일 때 아주 먼 미래 시각에 더하면 Instant 범위를 넘는다. 500이 아니라 그 행만 거절한다
        assertOnlyRoutineInvalid(sentAt = "2000-01-01T00:00:00Z") { id -> routineJson(id, clientUpdatedAt = "+999999999-12-31T23:59:59Z") }
    }

    @Test
    fun `시계 보정이 수정 시각을 2000년보다 앞으로 밀면 그 루틴만 INVALID다`() {
        val issued = client.createAnonymous()
        val bad = UUID.randomUUID().toString()
        val good = UUID.randomUUID().toString()
        // 기기 시계가 76년 넘게 빠르다. 보정하면 2000년 첫 순간의 수정은 그보다 앞으로 간다
        val body =
            pushJson(
                routines =
                    listOf(
                        routineJson(bad, clientUpdatedAt = "2000-01-01T00:00:00Z"),
                        routineJson(good, clientUpdatedAt = "2099-12-31T23:00:00Z"),
                    ),
                sentAt = "2100-01-01T00:00:00Z",
            )

        val response = client.push(issued.accessToken, body)

        assertThat(
            response.body,
        ).isEqualTo(json("""{"version":1,"rejected":[{"type":"routine","id":"$bad","reason":"INVALID"}],"records":[]}"""))
        assertThat(routineRow(jdbc, bad)).isNull()
        assertThat(routineRow(jdbc, good)!!.clientUpdatedAt).isEqualTo(MutableClock.START.minusSeconds(3600))
    }

    @Test
    fun `간소화 전 주기가 틀리면 그 루틴만 INVALID다`() {
        assertOnlyRoutineInvalid { id -> routineJson(id, originalSchedule = weekdays()) }
    }

    @Test
    fun `주기가 null이거나 요일이 틀리면 그 주기만 INVALID다`() {
        listOf<Any>(
            JSON_NULL,
            weekdays(),
            weekdays(8),
            weekdays(0),
            weekdays(1, 1),
            mapOf("type" to "weekdays", "days" to listOf("1")),
            mapOf("type" to "weekdays", "days" to listOf(1.5)),
            mapOf("type" to "monthly", "days" to listOf(1)),
            "weekdays",
        ).forEach { schedule -> assertOnlyScheduleInvalid(schedule) }
    }

    @Test
    fun `없는 루틴의 주기는 UNKNOWN_ROUTINE이다`() {
        val issued = client.createAnonymous()
        val missing = UUID.randomUUID().toString()

        val response = client.push(issued.accessToken, pushJson(schedules = listOf(scheduleJson(missing))))

        assertThat(response.body).isEqualTo(
            json(
                """{"version":0,"rejected":[""" +
                    """{"type":"schedule","routineId":"$missing","effectiveFrom":"$TODAY","reason":"UNKNOWN_ROUTINE"}],"records":[]}""",
            ),
        )
        assertThat(countSchedules(jdbc, issued.accountId)).isEqualTo(0)
    }

    @Test
    fun `다른 계정의 루틴 id는 INVALID이고 그 루틴을 바꾸지 않는다`() {
        val owner = client.createAnonymous()
        val other = client.createAnonymous()
        val id = UUID.randomUUID().toString()
        client.push(owner.accessToken, pushJson(routines = listOf(routineJson(id, name = "주인 이름"))))

        val response =
            client.push(
                other.accessToken,
                pushJson(
                    routines = listOf(routineJson(id, name = "남의 이름", clientUpdatedAt = editedAt(60))),
                    schedules = listOf(scheduleJson(id)),
                ),
            )

        assertThat(response.body).isEqualTo(
            json(
                """{"version":0,"rejected":[{"type":"routine","id":"$id","reason":"INVALID"},""" +
                    """{"type":"schedule","routineId":"$id","effectiveFrom":"$TODAY","reason":"INVALID"}],"records":[]}""",
            ),
        )
        val row = routineRow(jdbc, id)!!
        assertThat(row.name).isEqualTo("주인 이름")
        assertThat(row.accountId).isEqualTo(UUID.fromString(owner.accountId))
        assertThat(scheduleRow(jdbc, id)).isNull()
        assertThat(syncVersion(jdbc, other.accountId)).isEqualTo(0)
    }

    @Test
    fun `기록의 횟수·목표 횟수·기준 버전이 범위 밖이거나 정수가 아니면 그 기록만 INVALID다`() {
        listOf<(String) -> String>(
            { id -> recordJson(id, count = -1) },
            { id -> recordJson(id, count = 21) },
            { id -> recordJson(id, count = "3") },
            { id -> recordJson(id, count = 1.5) },
            { id -> recordJson(id, count = null) },
            { id -> recordJson(id, targetCount = 0) },
            { id -> recordJson(id, targetCount = 21) },
            { id -> recordJson(id, targetCount = "3") },
            { id -> recordJson(id, baseVersion = -1) },
            { id -> recordJson(id, baseVersion = "0") },
            { id -> recordJson(id, baseVersion = 1.5) },
            { id -> recordJson(id, baseVersion = null) },
            { id -> recordJson(id, clientUpdatedAt = "2023-11-14T21:13:20") },
            { id -> recordJson(id, clientUpdatedAt = "1999-12-31T23:59:59Z") },
        ).forEach { bad -> assertOnlyRecordInvalid(TODAY, bad = bad) }
    }

    @Test
    fun `기록 날짜가 형식이 틀리거나 2000년보다 이르거나 UTC+14 날짜보다 미래면 그 기록만 INVALID다`() {
        // 받은 시각은 UTC 2023-11-14 22:13:20이라 UTC+14로는 2023-11-15다
        listOf("2023/11/14", "2023-11-1", "2023-02-30", "+02023-11-14", "1999-12-31", "2023-11-16").forEach { date ->
            assertOnlyRecordInvalid(date) { id -> recordJson(id, date = date) }
        }
    }

    @Test
    fun `기록 날짜는 받은 시각의 UTC+14 날짜까지 받는다`() {
        val issued = client.createAnonymous()
        val id = UUID.randomUUID().toString()

        val response =
            client.push(
                issued.accessToken,
                pushJson(routines = listOf(routineJson(id)), records = listOf(recordJson(id, date = "2023-11-15"))),
            )

        assertThat(response.body).isEqualTo(
            json("""{"version":2,"rejected":[],"records":[${pushedRecordJson(id, date = "2023-11-15", version = 2)}]}"""),
        )
        assertThat(recordRow(jdbc, issued.accountId, id, "2023-11-15")).isNotNull()
    }

    @Test
    fun `없는 루틴의 기록은 UNKNOWN_ROUTINE이다`() {
        val issued = client.createAnonymous()
        val missing = UUID.randomUUID().toString()

        val response = client.push(issued.accessToken, pushJson(records = listOf(recordJson(missing))))

        assertThat(response.body).isEqualTo(
            json(
                """{"version":0,"rejected":[{"type":"record","routineId":"$missing","date":"$TODAY","reason":"UNKNOWN_ROUTINE"}],"records":[]}""",
            ),
        )
        assertThat(countRecords(jdbc, issued.accountId)).isEqualTo(0)
    }

    @Test
    fun `다른 계정의 루틴에 단 기록은 INVALID이고 저장하지 않는다`() {
        val owner = client.createAnonymous()
        val other = client.createAnonymous()
        val id = UUID.randomUUID().toString()
        client.push(owner.accessToken, pushJson(routines = listOf(routineJson(id))))

        val response = client.push(other.accessToken, pushJson(records = listOf(recordJson(id))))

        assertThat(response.body).isEqualTo(
            json("""{"version":0,"rejected":[{"type":"record","routineId":"$id","date":"$TODAY","reason":"INVALID"}],"records":[]}"""),
        )
        assertThat(countRecords(jdbc, other.accountId)).isEqualTo(0)
        assertThat(countRecords(jdbc, owner.accountId)).isEqualTo(0)
        assertThat(syncVersion(jdbc, other.accountId)).isEqualTo(0)
    }

    @Test
    fun `시계 보정이 기록 수정 시각을 2000년보다 앞으로 밀면 그 기록만 INVALID다`() {
        // 기기 시계가 9999년이라 보정이 수천 년을 뺀다
        assertOnlyRecordInvalid(TODAY, sentAt = "9999-01-01T00:00:00Z") { id ->
            recordJson(id, clientUpdatedAt = "2000-01-01T00:00:00Z")
        }
    }

    @Test
    fun `묶음 모양이 틀리면 400이고 아무것도 저장하지 않는다`() {
        val issued = client.createAnonymous()
        val routine = routineJson()
        val tooMany = List(500) { routineJson() }
        listOf(
            "[]",
            "\"sync\"",
            """{"routines":[$routine]}""",
            """{"sentAt":"2023-11-14T22:13:20","routines":[$routine]}""",
            """{"sentAt":123,"routines":[$routine]}""",
            """{"sentAt":"1999-12-31T23:59:59Z","routines":[$routine]}""",
            """{"sentAt":"+10000-01-01T00:00:00Z","routines":[$routine]}""",
            """{"sentAt":"$SENT_AT","routines":$routine}""",
            """{"sentAt":"$SENT_AT","routines":[$routine],"schedules":"x"}""",
            """{"sentAt":"$SENT_AT","routines":[$routine],"records":{}}""",
            pushJson(routines = tooMany, records = listOf(recordJson(UUID.randomUUID().toString()))),
            "{",
        ).forEach { body ->
            val response = client.push(issued.accessToken, body)

            assertThat(response.status).withFailMessage("본문: %s", body.take(120)).isEqualTo(400)
            assertThat(response.body).isEqualTo(json("""{"code":"INVALID_REQUEST"}"""))
        }
        assertThat(countRoutines(jdbc, issued.accountId)).isEqualTo(0)
        assertThat(syncVersion(jdbc, issued.accountId)).isEqualTo(0)
    }

    @Test
    fun `합계 500행까지는 받는다`() {
        val issued = client.createAnonymous()

        val response = client.push(issued.accessToken, pushJson(routines = List(500) { routineJson() }))

        assertThat(response.body).isEqualTo(json("""{"version":500,"rejected":[],"records":[]}"""))
        assertThat(countRoutines(jdbc, issued.accountId)).isEqualTo(500)
    }

    @Test
    fun `토큰이 없으면 push와 pull 모두 401이다`() {
        val id = UUID.randomUUID().toString()

        assertThat(client.push(null, pushJson(routines = listOf(routineJson(id)))).status).isEqualTo(401)
        assertThat(client.pull(null).status).isEqualTo(401)
        assertThat(routineRow(jdbc, id)).isNull()
    }

    @Test
    fun `삭제된 계정의 토큰이면 push와 pull 모두 401과 invalid_token이고 저장하지 않는다`() {
        val issued = client.createAnonymous()
        markDeleted(jdbc, issued.accountId)
        val id = UUID.randomUUID().toString()

        val pushed = client.pushRequest(issued.accessToken, pushJson(routines = listOf(routineJson(id)))).returnResult(String::class.java)
        val pulled = client.pullRequest(issued.accessToken).returnResult(String::class.java)

        listOf(pushed, pulled).forEach { result ->
            assertThat(result.status.value()).isEqualTo(401)
            assertThat(result.responseHeaders.getFirst(HttpHeaders.WWW_AUTHENTICATE)).contains("invalid_token")
            assertThat(result.responseBody).isNullOrEmpty()
        }
        assertThat(routineRow(jdbc, id)).isNull()
    }

    // 틀린 루틴과 정상 루틴을 한 push로 보내 틀린 것만 거절되고 정상 것은 저장되는지 본다
    private fun assertOnlyRoutineInvalid(
        sentAt: String = SENT_AT,
        bad: (String) -> String,
    ) {
        val issued = client.createAnonymous()
        val badId = UUID.randomUUID().toString()
        val good = UUID.randomUUID().toString()
        val body = pushJson(routines = listOf(bad(badId), routineJson(good)), sentAt = sentAt)

        val response = client.push(issued.accessToken, body)

        assertThat(response.body)
            .withFailMessage("본문: %s 응답: %s", body, response.body)
            .isEqualTo(json("""{"version":1,"rejected":[{"type":"routine","id":"$badId","reason":"INVALID"}],"records":[]}"""))
        assertThat(routineRow(jdbc, badId)).isNull()
        assertThat(routineRow(jdbc, good)).isNotNull()
    }

    // 루틴 하나와 틀린 기록·정상 기록(다른 날짜)을 한 push로 보내 틀린 기록만 거절되는지 본다. date는 응답에 돌아올 날짜다
    private fun assertOnlyRecordInvalid(
        date: String,
        sentAt: String = SENT_AT,
        bad: (String) -> String,
    ) {
        val issued = client.createAnonymous()
        val id = UUID.randomUUID().toString()
        val goodDate = "2023-11-10"
        val body =
            pushJson(
                routines = listOf(routineJson(id, clientUpdatedAt = sentAt)),
                records = listOf(bad(id), recordJson(id, date = goodDate, clientUpdatedAt = sentAt)),
                sentAt = sentAt,
            )

        val response = client.push(issued.accessToken, body)

        assertThat(response.body)
            .withFailMessage("본문: %s 응답: %s", body, response.body)
            .isEqualTo(
                json(
                    """{"version":2,"rejected":[{"type":"record","routineId":"$id","date":"$date","reason":"INVALID"}],""" +
                        """"records":[${pushedRecordJson(id, date = goodDate, version = 2)}]}""",
                ),
            )
        assertThat(countRecords(jdbc, issued.accountId)).isEqualTo(1)
        assertThat(recordRow(jdbc, issued.accountId, id, goodDate)).isNotNull()
    }

    private fun assertOnlyScheduleInvalid(schedule: Any) {
        val issued = client.createAnonymous()
        val id = UUID.randomUUID().toString()
        val body =
            pushJson(
                routines = listOf(routineJson(id)),
                schedules = listOf(scheduleJson(id, effectiveFrom = "2023-11-13", schedule = schedule), scheduleJson(id)),
            )

        val response = client.push(issued.accessToken, body)

        assertThat(response.body)
            .withFailMessage("본문: %s 응답: %s", body, response.body)
            .isEqualTo(
                json(
                    """{"version":2,"rejected":[""" +
                        """{"type":"schedule","routineId":"$id","effectiveFrom":"2023-11-13","reason":"INVALID"}],"records":[]}""",
                ),
            )
        assertThat(scheduleRow(jdbc, id, "2023-11-13")).isNull()
        assertThat(scheduleRow(jdbc, id)).isNotNull()
    }
}
