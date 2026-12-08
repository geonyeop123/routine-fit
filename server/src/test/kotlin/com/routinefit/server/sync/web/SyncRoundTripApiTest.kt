package com.routinefit.server.sync.web

import com.routinefit.server.account.web.createAnonymous
import com.routinefit.server.account.web.json
import com.routinefit.server.support.IntegrationTest
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.jdbc.core.simple.JdbcClient
import org.springframework.test.web.servlet.client.RestTestClient
import tools.jackson.databind.JsonNode
import tools.jackson.databind.node.ObjectNode
import java.util.UUID

class SyncRoundTripApiTest(
    @Autowired private val client: RestTestClient,
    @Autowired private val jdbc: JdbcClient,
) : IntegrationTest() {
    @Test
    fun `push한 루틴·주기·기록을 pull since=0이 같은 값과 서로 다른 양의 version으로 돌려준다`() {
        val issued = client.createAnonymous()
        val alive = UUID.randomUUID().toString()
        val deleted = UUID.randomUUID().toString()
        val pushed = client.push(issued.accessToken, fullPush(alive, deleted))
        // 루틴 둘(1·2), 주기(3) 다음 기록을 루틴 id 순으로 4·5에 쓴다
        val (first, second) = listOf(alive, deleted).sortedBy(UUID::fromString)
        val pushedRecords =
            mapOf(
                alive to { version: Long -> pushedRecordJson(alive, count = 3, targetCount = 4, version = version) },
                deleted to { version: Long -> pushedRecordJson(deleted, date = "2023-11-11", count = 0, version = version) },
            )
        assertThat(pushed.body).isEqualTo(
            json("""{"version":5,"rejected":[],"records":[${pushedRecords.getValue(first)(4)},${pushedRecords.getValue(second)(5)}]}"""),
        )

        val pulled = client.pull(issued.accessToken, since = 0)

        assertThat(pulled.status).isEqualTo(200)
        val body = pulled.body
        assertThat(body["version"].longValue()).isEqualTo(5)
        assertThat(body["hasMore"].booleanValue()).isFalse()
        val routines = body["routines"].associateBy { it["id"].stringValue() }
        assertThat(routines.keys).containsExactlyInAnyOrder(alive, deleted)
        assertThat(withoutVersion(routines.getValue(alive))).isEqualTo(
            json(
                """{"id":"$alive","name":"물 2리터 마시기","targetCount":4,"shortName":"물 한 컵","originalName":"물 3리터 마시기",
                "originalSchedule":{"type":"weekdays","days":[1,2,3,4,5,6,7]},"originalTargetCount":8,"completionMethod":"manual",
                "deleted":false,"deletedOn":null,"clientUpdatedAt":"${editedAt()}"}""",
            ),
        )
        assertThat(withoutVersion(routines.getValue(deleted))).isEqualTo(
            json(
                """{"id":"$deleted","name":"스트레칭","targetCount":1,"shortName":null,"originalName":null,"originalSchedule":null,
                "originalTargetCount":null,"completionMethod":"manual","deleted":true,"deletedOn":"2023-11-12",
                "clientUpdatedAt":"${editedAt(10)}"}""",
            ),
        )
        assertThat(body["schedules"]).hasSize(1)
        assertThat(withoutVersion(body["schedules"][0])).isEqualTo(
            json(
                """{"routineId":"$alive","effectiveFrom":"2023-11-01","schedule":{"type":"weekdays","days":[2,4,6]},
                "clientUpdatedAt":"${editedAt(20)}"}""",
            ),
        )
        assertThat(body["records"]).hasSize(2)
        val records = body["records"].associateBy { it["routineId"].stringValue() }
        assertThat(withoutVersion(records.getValue(alive))).isEqualTo(
            json("""{"routineId":"$alive","date":"$TODAY","count":3,"targetCount":4,"clientUpdatedAt":"${editedAt(30)}"}"""),
        )
        assertThat(withoutVersion(records.getValue(deleted))).isEqualTo(
            json("""{"routineId":"$deleted","date":"2023-11-11","count":0,"targetCount":1,"clientUpdatedAt":"${editedAt(40)}"}"""),
        )
        // 기록의 version은 서버 행의 version과 같다(앱이 baseVersion으로 쓴다)
        assertThat(records.getValue(alive)["version"].longValue()).isEqualTo(recordRow(jdbc, issued.accountId, alive)!!.version)
        assertThat(records.getValue(deleted)["version"].longValue())
            .isEqualTo(recordRow(jdbc, issued.accountId, deleted, "2023-11-11")!!.version)
        val versions =
            listOf(body["routines"], body["schedules"], body["records"])
                .flatMap { rows -> rows.toList().map { it["version"].longValue() } }
        assertThat(versions).containsExactlyInAnyOrder(1, 2, 3, 4, 5)
    }

    @Test
    fun `다른 계정의 pull에는 보이지 않는다`() {
        val owner = client.createAnonymous()
        val other = client.createAnonymous()
        client.push(owner.accessToken, fullPush(UUID.randomUUID().toString(), UUID.randomUUID().toString()))

        val pulled = client.pull(other.accessToken, since = 0)

        assertThat(pulled.status).isEqualTo(200)
        assertThat(pulled.body).isEqualTo(json("""{"version":0,"hasMore":false,"routines":[],"schedules":[],"records":[]}"""))
    }

    // 모든 필드를 채운 루틴, 지운 루틴, 주기 하나, 두 루틴의 기록
    private fun fullPush(
        alive: String,
        deleted: String,
    ): String =
        pushJson(
            routines =
                listOf(
                    routineJson(
                        alive,
                        name = "물 2리터 마시기",
                        targetCount = 4,
                        shortName = "물 한 컵",
                        originalName = "물 3리터 마시기",
                        originalSchedule = weekdays(7, 1, 2, 3, 4, 5, 6),
                        originalTargetCount = 8,
                        clientUpdatedAt = editedAt(),
                    ),
                    routineJson(deleted, name = "스트레칭", deleted = true, deletedOn = "2023-11-12", clientUpdatedAt = editedAt(10)),
                ),
            schedules =
                listOf(
                    scheduleJson(alive, effectiveFrom = "2023-11-01", schedule = weekdays(6, 2, 4), clientUpdatedAt = editedAt(20)),
                ),
            records =
                listOf(
                    recordJson(alive, count = 3, targetCount = 4, clientUpdatedAt = editedAt(30)),
                    recordJson(deleted, date = "2023-11-11", count = 0, targetCount = 1, clientUpdatedAt = editedAt(40)),
                ),
        )

    private fun withoutVersion(row: JsonNode): JsonNode {
        assertThat(row["version"].longValue()).isPositive()
        return (row.deepCopy() as ObjectNode).apply { remove("version") }
    }
}
