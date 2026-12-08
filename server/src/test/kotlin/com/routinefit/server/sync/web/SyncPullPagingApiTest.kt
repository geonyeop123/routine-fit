package com.routinefit.server.sync.web

import com.routinefit.server.account.web.createAnonymous
import com.routinefit.server.account.web.json
import com.routinefit.server.account.web.toApiResponse
import com.routinefit.server.support.IntegrationTest
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.http.HttpHeaders
import org.springframework.jdbc.core.simple.JdbcClient
import org.springframework.test.web.servlet.client.RestTestClient
import tools.jackson.databind.JsonNode
import java.time.LocalDate
import java.util.UUID

class SyncPullPagingApiTest(
    @Autowired private val client: RestTestClient,
    @Autowired private val jdbc: JdbcClient,
) : IntegrationTest() {
    @Test
    fun `행이 500개를 넘으면 500개와 hasMore와 마지막 버전을 준다`() {
        val seeded = seed()

        val page = client.pull(seeded.accessToken, since = 0)

        assertThat(page.status).isEqualTo(200)
        assertThat(page.body["hasMore"].booleanValue()).isTrue()
        assertThat(page.body["version"].longValue()).isEqualTo(500)
        assertThat(versions(page.body)).hasSize(500).containsExactlyInAnyOrderElementsOf(1L..500L)
    }

    @Test
    fun `이어 부르면 겹침과 빠짐 없이 나머지를 받고 마지막은 hasMore=false와 계정 버전이다`() {
        val seeded = seed()

        val first = client.pull(seeded.accessToken, since = 0)
        val second = client.pull(seeded.accessToken, since = first.body["version"].longValue())

        assertThat(second.status).isEqualTo(200)
        assertThat(second.body["hasMore"].booleanValue()).isFalse()
        assertThat(second.body["version"].longValue()).isEqualTo(syncVersion(jdbc, seeded.accountId)).isEqualTo(TOTAL_ROWS)
        assertThat(versions(second.body)).containsExactlyInAnyOrderElementsOf(501L..TOTAL_ROWS)
        // 두 페이지를 합치면 루틴 1개와 기록 600행이 한 번씩이다
        val routineIds = (first.body["routines"] + second.body["routines"]).map { it["id"].stringValue() }
        assertThat(routineIds).containsExactly(seeded.routineId)
        val recordKeys = (first.body["records"] + second.body["records"]).map { it["routineId"].stringValue() to it["date"].stringValue() }
        assertThat(recordKeys).containsExactlyInAnyOrderElementsOf(seeded.dates.map { seeded.routineId to it })
    }

    @Test
    fun `since가 음수나 숫자가 아니면 400 INVALID_REQUEST`() {
        val issued = client.createAnonymous()

        for (since in listOf("-1", "abc", "1.5", "", "99999999999999999999")) {
            val response =
                client
                    .get()
                    .uri("/sync/pull?since=$since")
                    .headers { it.set(HttpHeaders.AUTHORIZATION, "Bearer ${issued.accessToken}") }
                    .exchange()
                    .toApiResponse()

            assertThat(response.status).withFailMessage("since=%s: %s", since, response).isEqualTo(400)
            assertThat(response.body).isEqualTo(json("""{"code":"INVALID_REQUEST"}"""))
        }
    }

    @Test
    fun `since를 빼면 0으로 본다`() {
        val seeded = seed()

        val omitted = client.pull(seeded.accessToken)

        assertThat(omitted.status).isEqualTo(200)
        assertThat(omitted.body).isEqualTo(client.pull(seeded.accessToken, since = 0).body)
        assertThat(omitted.body["version"].longValue()).isEqualTo(500)
    }

    @Test
    fun `since가 현재 버전보다 커도 빈 결과와 현재 버전을 준다`() {
        val seeded = seed()

        val pulled = client.pull(seeded.accessToken, since = TOTAL_ROWS + 1000)

        assertThat(pulled.status).isEqualTo(200)
        assertThat(pulled.body).isEqualTo(
            json("""{"version":$TOTAL_ROWS,"hasMore":false,"routines":[],"schedules":[],"records":[]}"""),
        )
    }

    private data class Seeded(
        val accessToken: String,
        val accountId: String,
        val routineId: String,
        val dates: List<String>,
    )

    // 루틴 1개와 서로 다른 날짜의 기록 600행. push 한도(500행) 때문에 두 번에 나눠 보낸다
    private fun seed(): Seeded {
        val issued = client.createAnonymous()
        val routineId = UUID.randomUUID().toString()
        val dates = (0L until RECORDS).map { LocalDate.parse(TODAY).minusDays(it).toString() }
        val records = dates.map { recordJson(routineId, date = it) }
        val firstPush = client.push(issued.accessToken, pushJson(routines = listOf(routineJson(routineId)), records = records.take(300)))
        val secondPush = client.push(issued.accessToken, pushJson(records = records.drop(300)))
        // 루틴이 1을 쓰고, 기록은 날짜 순으로 2부터 이어서 쓴다
        assertThat(firstPush.body).isEqualTo(pushBody(301, routineId, dates.take(300), firstVersion = 2))
        assertThat(secondPush.body).isEqualTo(pushBody(TOTAL_ROWS, routineId, dates.drop(300), firstVersion = 302))
        return Seeded(issued.accessToken, issued.accountId, routineId, dates)
    }

    private fun pushBody(
        version: Long,
        routineId: String,
        dates: List<String>,
        firstVersion: Long,
    ): JsonNode {
        val records = dates.sorted().mapIndexed { i, date -> pushedRecordJson(routineId, date = date, version = firstVersion + i) }
        return json("""{"version":$version,"rejected":[],"records":${records.joinToString(",", "[", "]")}}""")
    }

    private fun versions(body: JsonNode): List<Long> =
        listOf(body["routines"], body["schedules"], body["records"]).flatMap { rows -> rows.toList().map { it["version"].longValue() } }

    private operator fun JsonNode.plus(other: JsonNode): List<JsonNode> = toList() + other.toList()

    private companion object {
        const val RECORDS = 600L
        const val TOTAL_ROWS = RECORDS + 1
    }
}
