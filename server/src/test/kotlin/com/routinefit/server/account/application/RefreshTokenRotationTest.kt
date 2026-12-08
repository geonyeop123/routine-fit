package com.routinefit.server.account.application

import com.routinefit.server.support.IntegrationTest
import com.routinefit.server.support.MutableClock
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import org.springframework.beans.factory.annotation.Autowired
import java.time.Duration
import java.util.concurrent.CompletableFuture
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

class RefreshTokenRotationTest(
    @Autowired private val service: AccountService,
    @Autowired private val clock: MutableClock,
) : IntegrationTest() {
    @Test
    fun `새 토큰이 처음 쓰이기 전까지 부모는 계속 갱신되고, 쓰인 뒤 60초까지만 받아 준다`() {
        val root = service.createAnonymous().refreshToken
        val firstChild = service.refresh(root).refreshToken
        assertThat(firstChild).isNotEqualTo(root)

        clock.advance(Duration.ofHours(1))
        val secondChild = service.refresh(root).refreshToken

        clock.advance(Duration.ofMinutes(1))
        val usedAt = clock.instant()
        service.refresh(secondChild)

        clock.set(usedAt.plusSeconds(60))
        service.refresh(root)
        service.refresh(firstChild)

        clock.set(usedAt.plusSeconds(61))
        assertThrows<InvalidRefreshTokenException> { service.refresh(root) }
        assertThrows<InvalidRefreshTokenException> { service.refresh(firstChild) }
    }

    @Test
    fun `쓰이지 않은 자식은 최신 5개만 남는다`() {
        val root = service.createAnonymous().refreshToken
        val children = (1..20).map { service.refresh(root).refreshToken }

        children.take(15).forEach { child ->
            assertThrows<InvalidRefreshTokenException> { service.refresh(child) }
        }
        children.takeLast(5).forEach { child -> service.refresh(child) }
    }

    @Test
    fun `같은 토큰으로 동시에 갱신해도 둘 다 성공하고 받은 토큰도 모두 쓸 수 있다`() {
        val root = service.createAnonymous().refreshToken
        val start = CountDownLatch(1)
        val executor = Executors.newFixedThreadPool(2)
        try {
            val futures =
                List(2) {
                    CompletableFuture.supplyAsync({
                        start.await()
                        service.refresh(root).refreshToken
                    }, executor)
                }
            start.countDown()
            val children = futures.map { it.get(10, TimeUnit.SECONDS) }

            assertThat(children).doesNotHaveDuplicates()
            children.forEach { child -> service.refresh(child) }
        } finally {
            executor.shutdownNow()
        }
    }

    @Test
    fun `없는 토큰은 거절된다`() {
        assertThrows<InvalidRefreshTokenException> { service.refresh("no-such-token") }
    }
}
