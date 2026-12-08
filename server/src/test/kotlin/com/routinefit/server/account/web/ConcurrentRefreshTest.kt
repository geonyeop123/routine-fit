package com.routinefit.server.account.web

import com.routinefit.server.support.IntegrationTest
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.test.web.servlet.client.RestTestClient
import java.util.concurrent.CompletableFuture
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

class ConcurrentRefreshTest(
    @Autowired private val client: RestTestClient,
) : IntegrationTest() {
    @Test
    fun `같은 토큰으로 동시에 갱신하면 둘 다 200이고 받은 두 토큰도 모두 갱신된다`() {
        val root = client.createAnonymous().refreshToken
        val start = CountDownLatch(1)
        val executor = Executors.newFixedThreadPool(2)
        try {
            val futures =
                List(2) {
                    CompletableFuture.supplyAsync({
                        start.await()
                        client.refresh(root)
                    }, executor)
                }
            start.countDown()
            val responses = futures.map { it.get(30, TimeUnit.SECONDS) }

            assertThat(responses.map { it.status }).containsExactly(200, 200)
            val children = responses.map { it.refreshToken }
            assertThat(children).doesNotHaveDuplicates()
            children.forEach { child -> assertThat(client.refresh(child).status).isEqualTo(200) }
        } finally {
            executor.shutdownNow()
        }
    }

    @Test
    fun `같은 토큰으로 20번 갱신하고 자식을 쓰지 않으면 마지막 5개만 갱신된다`() {
        val root = client.createAnonymous().refreshToken
        val children =
            (1..20).map {
                val response = client.refresh(root)
                assertThat(response.status).isEqualTo(200)
                response.refreshToken
            }

        // 앞 15개를 먼저 본다. 뒤 5개 중 하나를 쓰면 형제가 60초 뒤 폐기되므로, 시계를 움직이지 않고 유예 안에서 확인한다
        children.take(15).forEach { child ->
            val response = client.refresh(child)
            assertThat(response.status).isEqualTo(401)
            assertThat(response.body).isEqualTo(INVALID_REFRESH_TOKEN_BODY)
        }
        children.takeLast(5).forEach { child -> assertThat(client.refresh(child).status).isEqualTo(200) }
    }
}
