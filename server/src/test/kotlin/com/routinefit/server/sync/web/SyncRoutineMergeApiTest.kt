package com.routinefit.server.sync.web

import com.routinefit.server.account.web.createAnonymous
import com.routinefit.server.account.web.json
import com.routinefit.server.support.IntegrationTest
import com.routinefit.server.support.MutableClock
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.jdbc.core.simple.JdbcClient
import org.springframework.test.web.servlet.client.RestTestClient
import java.time.Duration
import java.time.LocalDate
import java.util.UUID

class SyncRoutineMergeApiTest(
    @Autowired private val client: RestTestClient,
    @Autowired private val jdbc: JdbcClient,
    @Autowired private val clock: MutableClock,
) : IntegrationTest() {
    @Test
    fun `더 이른 clientUpdatedAt의 루틴 push는 값을 바꾸지 않는다`() {
        val issued = client.createAnonymous()
        val id = UUID.randomUUID().toString()
        client.push(issued.accessToken, pushJson(routines = listOf(routineJson(id, name = "새 이름", clientUpdatedAt = editedAt(60)))))

        val response =
            client.push(
                issued.accessToken,
                pushJson(routines = listOf(routineJson(id, name = "옛 이름", clientUpdatedAt = editedAt()))),
            )

        assertThat(response.status).isEqualTo(200)
        assertThat(response.body).isEqualTo(json("""{"version":1,"rejected":[],"records":[]}"""))
        val row = routineRow(jdbc, id)!!
        assertThat(row.name).isEqualTo("새 이름")
        assertThat(row.version).isEqualTo(1)
        assertThat(syncVersion(jdbc, issued.accountId)).isEqualTo(1)
    }

    @Test
    fun `같은 push를 두 번 보내면 두 번째는 sync_version을 올리지 않는다`() {
        val issued = client.createAnonymous()
        val id = UUID.randomUUID().toString()
        val body = pushJson(routines = listOf(routineJson(id)), schedules = listOf(scheduleJson(id)))
        val first = client.push(issued.accessToken, body)

        val second = client.push(issued.accessToken, body)

        assertThat(first.body).isEqualTo(json("""{"version":2,"rejected":[],"records":[]}"""))
        assertThat(second.body).isEqualTo(json("""{"version":2,"rejected":[],"records":[]}"""))
        assertThat(syncVersion(jdbc, issued.accountId)).isEqualTo(2)
        assertThat(routineRow(jdbc, id)!!.version).isEqualTo(1)
        assertThat(scheduleRow(jdbc, id)!!.version).isEqualTo(2)
    }

    @Test
    fun `시계가 10분 빠른 기기의 재전송도 sync_version을 올리지 않는다`() {
        val issued = client.createAnonymous()
        val id = UUID.randomUUID().toString()
        val fast = Duration.ofMinutes(10)
        // 기기 시계로 보낸 시각의 1분 전에 고쳤다. 실제로는 받은 시각의 1분 전이다
        val edited =
            MutableClock.START
                .plus(fast)
                .minusSeconds(60)
                .toString()
        val routine = routineJson(id, clientUpdatedAt = edited)
        client.push(issued.accessToken, pushJson(routines = listOf(routine), sentAt = MutableClock.START.plus(fast).toString()))
        clock.advance(Duration.ofMinutes(1))

        val resent =
            client.push(
                issued.accessToken,
                pushJson(
                    routines = listOf(routine),
                    sentAt =
                        MutableClock.START
                            .plusSeconds(60)
                            .plus(fast)
                            .toString(),
                ),
            )

        assertThat(resent.body).isEqualTo(json("""{"version":1,"rejected":[],"records":[]}"""))
        assertThat(syncVersion(jdbc, issued.accountId)).isEqualTo(1)
        // 기기 시계 오차를 뺀 실제 수정 시각으로 저장한다
        assertThat(routineRow(jdbc, id)!!.clientUpdatedAt).isEqualTo(MutableClock.START.minusSeconds(60))
    }

    @Test
    fun `시계가 빠른 기기의 먼저 한 수정은 정상 기기의 나중 수정에 진다`() {
        val issued = client.createAnonymous()
        val id = UUID.randomUUID().toString()
        val fast = Duration.ofMinutes(10)
        // 정상 기기는 받은 시각 1분 전에 고쳤다
        client.push(
            issued.accessToken,
            pushJson(routines = listOf(routineJson(id, name = "정상 기기", clientUpdatedAt = MutableClock.START.minusSeconds(60).toString()))),
        )

        // 빠른 기기는 실제로 2분 전에 고쳤지만 기기 시계로는 받은 시각보다 8분 늦다
        val response =
            client.push(
                issued.accessToken,
                pushJson(
                    routines =
                        listOf(
                            routineJson(
                                id,
                                name = "빠른 기기",
                                clientUpdatedAt =
                                    MutableClock.START
                                        .plus(fast)
                                        .minusSeconds(120)
                                        .toString(),
                            ),
                        ),
                    sentAt = MutableClock.START.plus(fast).toString(),
                ),
            )

        assertThat(response.body).isEqualTo(json("""{"version":1,"rejected":[],"records":[]}"""))
        assertThat(routineRow(jdbc, id)!!.name).isEqualTo("정상 기기")
    }

    @Test
    fun `삭제는 더 이른 시각이어도 반영되고 되살아나지 않는다`() {
        val issued = client.createAnonymous()
        val id = UUID.randomUUID().toString()
        client.push(issued.accessToken, pushJson(routines = listOf(routineJson(id, clientUpdatedAt = editedAt(60)))))

        client.push(
            issued.accessToken,
            pushJson(routines = listOf(routineJson(id, deleted = true, deletedOn = TODAY, clientUpdatedAt = editedAt()))),
        )
        val renamed =
            client.push(
                issued.accessToken,
                pushJson(routines = listOf(routineJson(id, name = "새 이름", clientUpdatedAt = editedAt(120)))),
            )

        assertThat(renamed.body).isEqualTo(json("""{"version":3,"rejected":[],"records":[]}"""))
        val row = routineRow(jdbc, id)!!
        assertThat(row.name).isEqualTo("새 이름")
        assertThat(row.deleted).isTrue()
        assertThat(row.deletedOn).isEqualTo(LocalDate.parse(TODAY))
        val pulled = client.pull(issued.accessToken).body["routines"].single()
        assertThat(pulled["deleted"].asBoolean()).isTrue()
        assertThat(pulled["deletedOn"].asString()).isEqualTo(TODAY)
        assertThat(pulled["version"].asLong()).isEqualTo(3)
    }

    @Test
    fun `두 기기가 다른 날 지우면 이른 날이 남는다`() {
        val issued = client.createAnonymous()
        val id = UUID.randomUUID().toString()
        client.push(
            issued.accessToken,
            pushJson(routines = listOf(routineJson(id, deleted = true, deletedOn = TODAY, clientUpdatedAt = editedAt(60)))),
        )

        client.push(
            issued.accessToken,
            pushJson(routines = listOf(routineJson(id, deleted = true, deletedOn = "2023-11-12", clientUpdatedAt = editedAt()))),
        )

        val row = routineRow(jdbc, id)!!
        assertThat(row.deletedOn).isEqualTo(LocalDate.parse("2023-11-12"))
        assertThat(row.version).isEqualTo(2)
    }

    @Test
    fun `주기 행도 나중 수정이 이긴다`() {
        val issued = client.createAnonymous()
        val id = UUID.randomUUID().toString()
        client.push(
            issued.accessToken,
            pushJson(
                routines = listOf(routineJson(id)),
                schedules = listOf(scheduleJson(id, schedule = weekdays(5, 1, 3), clientUpdatedAt = editedAt(60))),
            ),
        )

        val earlier =
            client.push(
                issued.accessToken,
                pushJson(schedules = listOf(scheduleJson(id, schedule = weekdays(2, 4), clientUpdatedAt = editedAt()))),
            )
        assertThat(earlier.body).isEqualTo(json("""{"version":2,"rejected":[],"records":[]}"""))
        assertThat(scheduleRow(jdbc, id)!!.schedule).isEqualTo(json("""{"type":"weekdays","days":[1,3,5]}"""))

        val later =
            client.push(
                issued.accessToken,
                pushJson(schedules = listOf(scheduleJson(id, schedule = weekdays(4, 2), clientUpdatedAt = editedAt(120)))),
            )
        assertThat(later.body).isEqualTo(json("""{"version":3,"rejected":[],"records":[]}"""))
        assertThat(scheduleRow(jdbc, id)!!.schedule).isEqualTo(json("""{"type":"weekdays","days":[2,4]}"""))
        val pulled = client.pull(issued.accessToken, since = 2).body
        assertThat(pulled["routines"].size()).isEqualTo(0)
        assertThat(pulled["schedules"].single()).isEqualTo(
            json(
                """{"routineId":"$id","effectiveFrom":"$TODAY","schedule":{"type":"weekdays","days":[2,4]},""" +
                    """"clientUpdatedAt":"${editedAt(120)}","version":3}""",
            ),
        )
    }

    @Test
    fun `같은 push 안의 같은 루틴은 차례로 병합한다`() {
        val issued = client.createAnonymous()
        val id = UUID.randomUUID().toString()

        val response =
            client.push(
                issued.accessToken,
                pushJson(
                    routines =
                        listOf(
                            routineJson(id, name = "옛 이름", clientUpdatedAt = editedAt()),
                            routineJson(id, name = "새 이름", clientUpdatedAt = editedAt(60)),
                            routineJson(id, name = "더 옛 이름", clientUpdatedAt = editedAt(-60)),
                        ),
                ),
            )

        assertThat(response.body).isEqualTo(json("""{"version":2,"rejected":[],"records":[]}"""))
        val row = routineRow(jdbc, id)!!
        assertThat(row.name).isEqualTo("새 이름")
        assertThat(row.version).isEqualTo(2)
    }

    @Test
    fun `빈 push는 버전을 바꾸지 않는다`() {
        val issued = client.createAnonymous()
        client.push(issued.accessToken, pushJson(routines = listOf(routineJson())))

        val response = client.push(issued.accessToken, pushJson())
        val withEmptyArrays =
            client.push(
                issued.accessToken,
                pushJson(routines = emptyList(), schedules = emptyList(), records = emptyList()),
            )

        assertThat(response.body).isEqualTo(json("""{"version":1,"rejected":[],"records":[]}"""))
        assertThat(withEmptyArrays.body).isEqualTo(json("""{"version":1,"rejected":[],"records":[]}"""))
        assertThat(syncVersion(jdbc, issued.accountId)).isEqualTo(1)
    }
}
