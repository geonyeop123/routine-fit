package com.routinefit.server.sync.web

import com.routinefit.server.account.web.createAnonymous
import com.routinefit.server.account.web.json
import com.routinefit.server.support.IntegrationTest
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.web.server.LocalServerPort
import org.springframework.jdbc.core.simple.JdbcClient
import org.springframework.test.web.servlet.client.RestTestClient
import tools.jackson.databind.JsonNode
import java.net.URI
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse
import java.time.LocalDate
import java.time.OffsetDateTime
import java.time.ZoneOffset
import java.util.UUID
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean

class SyncConcurrentPushTest(
    @Autowired private val client: RestTestClient,
    @Autowired private val jdbc: JdbcClient,
    @LocalServerPort private val port: Int,
) : IntegrationTest() {
    // 여러 스레드가 함께 쓴다. java.net.http.HttpClient는 스레드 안전하다
    private val http: HttpClient = HttpClient.newHttpClient()

    @Test
    fun `20개 스레드가 동시에 push하는 동안 pull 커서를 따라가도 기록을 빠짐없이 받고 버전은 1부터 20까지 한 번씩이다`() {
        val issued = client.createAnonymous()
        val accountId = UUID.fromString(issued.accountId)
        val routineId = insertRoutineAndSchedule(accountId)
        val dates = (0L until PUSHERS).map { LocalDate.parse(TODAY).minusDays(it).toString() }

        val pool = Executors.newFixedThreadPool(PUSHERS + 1)
        val start = CountDownLatch(1)
        val pushesDone = AtomicBoolean(false)
        val pulled = mutableListOf<Pair<String, String>>()
        var cursor = 0L
        try {
            val pushes =
                dates.map { date ->
                    pool.submit<HttpResponse<String>> {
                        start.await()
                        post("/sync/push", issued.accessToken, pushJson(records = listOf(recordJson(routineId.toString(), date = date))))
                    }
                }
            // push가 도는 동안 커서를 따라 pull을 되풀이한다. 응답의 version을 다음 since로 쓴다
            val puller =
                pool.submit {
                    start.await()
                    while (!pushesDone.get()) cursor = pullPage(issued.accessToken, cursor, pulled)
                }
            start.countDown()

            val responses = pushes.map { it.get(TIMEOUT_SECONDS, TimeUnit.SECONDS) }
            pushesDone.set(true)
            puller.get(TIMEOUT_SECONDS, TimeUnit.SECONDS)

            assertThat(responses.map { it.statusCode() }).allMatch { it == 200 }
            assertThat(responses.map { json(it.body())["rejected"] }).allMatch { it.isEmpty }
            // 각 push는 기록 1행만 바꾸므로 응답 version이 곧 그 행의 버전이다
            assertThat(responses.map { json(it.body())["version"].longValue() }).containsExactlyInAnyOrderElementsOf(1L..PUSHERS)
        } finally {
            pool.shutdownNow()
        }

        // 끝난 뒤 한 번 더 따라가 남은 페이지를 받는다
        cursor = pullPage(issued.accessToken, cursor, pulled)
        assertThat(cursor).isEqualTo(PUSHERS.toLong())
        // 기록마다 한 번만 push했으므로 커서를 따라가면 각 기록을 정확히 한 번 받는다
        assertThat(pulled).containsExactlyInAnyOrderElementsOf(dates.map { routineId.toString() to it })
        assertThat(recordVersions(accountId)).containsExactlyInAnyOrderElementsOf(1L..PUSHERS)
        assertThat(syncVersion(jdbc, issued.accountId)).isEqualTo(PUSHERS.toLong())
    }

    // since부터 hasMore가 false가 될 때까지 따라가 받은 기록 키를 모으고, 다음 since를 돌려준다
    private fun pullPage(
        accessToken: String,
        since: Long,
        into: MutableList<Pair<String, String>>,
    ): Long {
        var cursor = since
        do {
            val response = get("/sync/pull?since=$cursor", accessToken)
            assertThat(response.statusCode()).withFailMessage("pull: %s", response.body()).isEqualTo(200)
            val body: JsonNode = json(response.body())
            body["records"].forEach { into += it["routineId"].stringValue() to it["date"].stringValue() }
            assertThat(body["version"].longValue()).isGreaterThanOrEqualTo(cursor)
            cursor = body["version"].longValue()
        } while (body["hasMore"].booleanValue())
        return cursor
    }

    // 루틴과 주기를 version 0으로 직접 넣는다. 계정 sync_version은 0 그대로라 기록 push가 버전 1부터 받는다
    private fun insertRoutineAndSchedule(accountId: UUID): UUID {
        val routineId = UUID.randomUUID()
        val at = OffsetDateTime.ofInstant(EDITED_AT, ZoneOffset.UTC)
        jdbc
            .sql(
                """
                insert into routine (id, account_id, name, target_count, completion_method, deleted, version, client_updated_at, updated_at)
                values (:id, :accountId, '물 마시기', 1, 'manual', false, 0, :at, :at)
                """.trimIndent(),
            ).param("id", routineId)
            .param("accountId", accountId)
            .param("at", at)
            .update()
        jdbc
            .sql(
                """
                insert into routine_schedule (routine_id, effective_from, account_id, schedule, version, client_updated_at, updated_at)
                values (:routineId, :effectiveFrom, :accountId, cast('{"type":"weekdays","days":[1,2,3,4,5,6,7]}' as jsonb), 0, :at, :at)
                """.trimIndent(),
            ).param("routineId", routineId)
            .param("effectiveFrom", LocalDate.parse(TODAY).minusDays(PUSHERS.toLong()))
            .param("accountId", accountId)
            .param("at", at)
            .update()
        return routineId
    }

    private fun recordVersions(accountId: UUID): List<Long> =
        jdbc
            .sql("select version from day_record where account_id = :id")
            .param("id", accountId)
            .query { rs, _ -> rs.getLong("version") }
            .list()

    private fun post(
        path: String,
        accessToken: String,
        body: String,
    ): HttpResponse<String> =
        http.send(
            request(path, accessToken).header("Content-Type", "application/json").POST(HttpRequest.BodyPublishers.ofString(body)).build(),
            HttpResponse.BodyHandlers.ofString(),
        )

    private fun get(
        path: String,
        accessToken: String,
    ): HttpResponse<String> = http.send(request(path, accessToken).GET().build(), HttpResponse.BodyHandlers.ofString())

    private fun request(
        path: String,
        accessToken: String,
    ): HttpRequest.Builder =
        HttpRequest.newBuilder(URI.create("http://localhost:$port$path")).header("Authorization", "Bearer $accessToken")

    private companion object {
        const val PUSHERS = 20
        const val TIMEOUT_SECONDS = 60L
    }
}
