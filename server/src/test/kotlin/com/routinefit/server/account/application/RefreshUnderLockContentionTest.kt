package com.routinefit.server.account.application

import com.routinefit.server.support.IntegrationTest
import com.routinefit.server.support.MutableClock
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.jdbc.core.simple.JdbcClient
import org.springframework.transaction.support.TransactionTemplate
import java.util.concurrent.CompletableFuture
import java.util.concurrent.CountDownLatch
import java.util.concurrent.ExecutionException
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

// 계정 잠금을 기다리는 사이 유예가 끝나면, 잠금을 얻은 뒤의 시각으로 판정해 거절해야 한다
class RefreshUnderLockContentionTest(
    @Autowired private val service: AccountService,
    @Autowired private val clock: MutableClock,
    @Autowired private val jdbc: JdbcClient,
    @Autowired private val transactions: TransactionTemplate,
) : IntegrationTest() {
    @Test
    fun `잠금을 기다리는 동안 유예가 끝난 부모 토큰은 거절된다`() {
        val issued = service.createAnonymous()
        val root = issued.refreshToken
        val child = service.refresh(root).refreshToken
        val usedAt = clock.instant()
        // 자식을 쓰면 부모의 retire_at이 usedAt + 60초가 된다
        service.refresh(child)

        val locked = CountDownLatch(1)
        val release = CountDownLatch(1)
        val executor = Executors.newFixedThreadPool(2)
        try {
            val holder =
                CompletableFuture.runAsync({
                    transactions.executeWithoutResult {
                        jdbc
                            .sql("select id from account where id = :id for update")
                            .param("id", issued.accountId)
                            .query()
                            .singleRow()
                        locked.countDown()
                        release.await(WAIT_SECONDS, TimeUnit.SECONDS)
                    }
                }, executor)
            assertThat(locked.await(WAIT_SECONDS, TimeUnit.SECONDS)).isTrue()

            val refresh = CompletableFuture.supplyAsync({ service.refresh(root) }, executor)
            awaitLockWaiter()

            clock.set(usedAt.plusSeconds(61))
            release.countDown()
            holder.get(WAIT_SECONDS, TimeUnit.SECONDS)

            val failure = assertThrows<ExecutionException> { refresh.get(WAIT_SECONDS, TimeUnit.SECONDS) }
            assertThat(failure.cause).isInstanceOf(InvalidRefreshTokenException::class.java)
        } finally {
            release.countDown()
            executor.shutdownNow()
        }
    }

    // 갱신이 정말 계정 잠금에서 기다리는지 Postgres에 물어 확인한다
    private fun awaitLockWaiter() {
        val deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(WAIT_SECONDS)
        while (System.nanoTime() < deadline) {
            val waiting = jdbc.sql("select count(*) from pg_locks where not granted").query(Long::class.java).single()
            if (waiting > 0) return
            Thread.sleep(POLL_MILLIS)
        }
        error("갱신이 계정 잠금에서 기다리지 않았다")
    }

    private companion object {
        const val WAIT_SECONDS = 10L
        const val POLL_MILLIS = 20L
    }
}
