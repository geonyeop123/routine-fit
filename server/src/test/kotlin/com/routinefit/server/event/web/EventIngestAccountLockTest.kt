package com.routinefit.server.event.web

import com.routinefit.server.account.web.createAnonymous
import com.routinefit.server.support.IntegrationTest
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.jdbc.core.simple.JdbcClient
import org.springframework.test.web.servlet.client.RestTestClient
import org.springframework.transaction.support.TransactionTemplate
import java.util.UUID
import java.util.concurrent.CompletableFuture
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

// 계정 삭제·합치기(#9)는 계정 행을 FOR UPDATE로 잠그고 상태를 바꾼 뒤 이벤트를 다른 계정 id로 옮긴다.
// 삭제 API가 아직 없으므로 같은 트랜잭션을 SQL로 흉내 내 수집과 겹쳐 본다
class EventIngestAccountLockTest(
    @Autowired private val client: RestTestClient,
    @Autowired private val jdbc: JdbcClient,
    @Autowired private val transactions: TransactionTemplate,
) : IntegrationTest() {
    @Test
    fun `삭제 트랜잭션이 계정을 잠근 동안 온 수집은 삭제 뒤 401이고 원래 계정 id의 행이 남지 않는다`() {
        val issued = client.createAnonymous()
        val accountId = UUID.fromString(issued.accountId)
        val replacement = UUID.randomUUID()
        val eventIds = List(3) { UUID.randomUUID() }

        val locked = CountDownLatch(1)
        val ingestStarted = CountDownLatch(1)
        val executor = Executors.newFixedThreadPool(2)
        try {
            val deletion =
                CompletableFuture.runAsync({
                    transactions.executeWithoutResult {
                        lockForUpdate(accountId)
                        markDeleted(accountId)
                        moveEvents(accountId, replacement)
                        locked.countDown()
                        ingestStarted.await(WAIT_SECONDS, TimeUnit.SECONDS)
                        // 수집이 계정 잠금에 막힌 상태에서 커밋되게 기다린다. 잠금이 없으면 끝까지 기다린 뒤 커밋한다
                        awaitLockWaiter()
                    }
                }, executor)
            assertThat(locked.await(WAIT_SECONDS, TimeUnit.SECONDS)).isTrue()

            val ingest =
                CompletableFuture.supplyAsync({
                    ingestStarted.countDown()
                    client.postEvents(issued.accessToken, batchJson(eventIds.map { eventJson(it.toString()) })).status
                }, executor)
            deletion.get(WAIT_SECONDS, TimeUnit.SECONDS)

            assertThat(ingest.get(WAIT_SECONDS, TimeUnit.SECONDS)).isEqualTo(401)
            assertThat(countEvents(jdbc, accountId.toString())).isEqualTo(0)
            assertThat(countByIds(eventIds)).isEqualTo(0)
        } finally {
            executor.shutdownNow()
        }
    }

    @Test
    fun `잠금 전에 끝난 수집의 행은 삭제 트랜잭션이 함께 옮긴다`() {
        val issued = client.createAnonymous()
        val accountId = UUID.fromString(issued.accountId)
        val replacement = UUID.randomUUID()

        val response = client.postEvents(issued.accessToken, batchJson(List(3) { eventJson() }))
        assertThat(response.status).isEqualTo(200)

        transactions.executeWithoutResult {
            lockForUpdate(accountId)
            markDeleted(accountId)
            moveEvents(accountId, replacement)
        }

        assertThat(countEvents(jdbc, accountId.toString())).isEqualTo(0)
        assertThat(countEvents(jdbc, replacement.toString())).isEqualTo(3)
    }

    private fun lockForUpdate(accountId: UUID) {
        jdbc
            .sql("select id from account where id = :id for update")
            .param("id", accountId)
            .query()
            .singleRow()
    }

    private fun markDeleted(accountId: UUID) {
        jdbc
            .sql("update account set status = 'deleted' where id = :id")
            .param("id", accountId)
            .update()
    }

    // Task 3의 EventService.reassignAccount가 들어오기 전까지 같은 일을 SQL로 한다
    private fun moveEvents(
        from: UUID,
        to: UUID,
    ) {
        jdbc
            .sql("update event set account_id = :to where account_id = :from")
            .param("to", to)
            .param("from", from)
            .update()
    }

    private fun countByIds(ids: List<UUID>): Long =
        jdbc
            .sql("select count(*) from event where id in (:ids)")
            .param("ids", ids)
            .query(Long::class.javaObjectType)
            .single()

    // 수집이 정말 계정 잠금에서 기다리는지 Postgres에 물어 확인한다. 정해진 시간 안에 없으면 그냥 돌아간다
    private fun awaitLockWaiter() {
        val deadline = System.nanoTime() + TimeUnit.MILLISECONDS.toNanos(LOCK_WAIT_MILLIS)
        while (System.nanoTime() < deadline) {
            val waiting = jdbc.sql("select count(*) from pg_locks where not granted").query(Long::class.java).single()
            if (waiting > 0) return
            Thread.sleep(POLL_MILLIS)
        }
    }

    private companion object {
        const val WAIT_SECONDS = 10L
        const val LOCK_WAIT_MILLIS = 3_000L
        const val POLL_MILLIS = 20L
    }
}
