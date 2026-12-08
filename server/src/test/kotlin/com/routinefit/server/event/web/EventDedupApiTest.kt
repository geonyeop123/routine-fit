package com.routinefit.server.event.web

import com.routinefit.server.account.web.createAnonymous
import com.routinefit.server.account.web.json
import com.routinefit.server.support.IntegrationTest
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.jdbc.core.simple.JdbcClient
import org.springframework.test.web.servlet.client.RestTestClient
import java.util.UUID
import java.util.concurrent.CompletableFuture
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

class EventDedupApiTest(
    @Autowired private val client: RestTestClient,
    @Autowired private val jdbc: JdbcClient,
) : IntegrationTest() {
    @Test
    fun `같은 묶음을 다시 보내면 duplicates n이고 행 수가 그대로다`() {
        val issued = client.createAnonymous()
        val batch = batchJson(List(3) { eventJson() })

        val first = client.postEvents(issued.accessToken, batch)
        val second = client.postEvents(issued.accessToken, batch)

        assertThat(first.body).isEqualTo(json("""{"accepted":3,"duplicates":0,"rejected":0}"""))
        assertThat(second.status).isEqualTo(200)
        assertThat(second.body).isEqualTo(json("""{"accepted":0,"duplicates":3,"rejected":0}"""))
        assertThat(countEvents(jdbc, issued.accountId)).isEqualTo(3)
    }

    @Test
    fun `한 묶음 안의 같은 id는 한 행만 남고 하나는 duplicates로 센다`() {
        val issued = client.createAnonymous()
        val repeated = UUID.randomUUID().toString()

        val response =
            client.postEvents(
                issued.accessToken,
                batchJson(listOf(eventJson(repeated), eventJson(repeated, name = "routine_checked"), eventJson())),
            )

        assertThat(response.status).isEqualTo(200)
        assertThat(response.body).isEqualTo(json("""{"accepted":2,"duplicates":1,"rejected":0}"""))
        assertThat(countEvents(jdbc, issued.accountId)).isEqualTo(2)
        // 먼저 온 것이 남는다
        assertThat(eventRows(jdbc, issued.accountId).single { it.id.toString() == repeated }.name).isEqualTo("app_active")
    }

    @Test
    fun `같은 묶음을 동시에 두 번 보내면 accepted 합이 n이고 행은 n개다`() {
        val issued = client.createAnonymous()
        val batch = batchJson(List(5) { eventJson() })
        val start = CountDownLatch(1)
        val executor = Executors.newFixedThreadPool(2)
        try {
            val futures =
                List(2) {
                    CompletableFuture.supplyAsync({
                        start.await()
                        client.postEvents(issued.accessToken, batch)
                    }, executor)
                }
            start.countDown()
            val responses = futures.map { it.get(30, TimeUnit.SECONDS) }

            assertThat(responses.map { it.status }).containsExactly(200, 200)
            assertThat(responses.sumOf { it.body["accepted"].asInt() }).isEqualTo(5)
            assertThat(responses.sumOf { it.body["duplicates"].asInt() }).isEqualTo(5)
            assertThat(countEvents(jdbc, issued.accountId)).isEqualTo(5)
        } finally {
            executor.shutdownNow()
        }
    }
}
