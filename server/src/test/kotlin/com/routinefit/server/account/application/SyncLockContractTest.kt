package com.routinefit.server.account.application

import com.routinefit.server.support.IntegrationTest
import org.assertj.core.api.Assertions.assertThat
import org.assertj.core.api.Assertions.assertThatThrownBy
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.jdbc.core.simple.JdbcClient
import org.springframework.transaction.IllegalTransactionStateException
import org.springframework.transaction.support.TransactionTemplate

// 동기화 잠금은 부른 쪽 트랜잭션이 끝날 때까지 이어져야 뜻이 있다. 혼자 커밋해 바로 풀리는 호출을 막는다
class SyncLockContractTest(
    @Autowired private val service: AccountService,
    @Autowired private val transactions: TransactionTemplate,
    @Autowired private val jdbc: JdbcClient,
) : IntegrationTest() {
    @Test
    fun `lockForSync는 트랜잭션 없이 부르면 IllegalTransactionStateException을 던진다`() {
        val created = service.createAnonymous()

        assertThatThrownBy { service.lockForSync(created.accountId) }
            .isInstanceOf(IllegalTransactionStateException::class.java)
    }

    @Test
    fun `advanceSyncVersion은 트랜잭션 없이 부르면 IllegalTransactionStateException을 던진다`() {
        val created = service.createAnonymous()

        assertThatThrownBy { service.advanceSyncVersion(created.accountId, 1) }
            .isInstanceOf(IllegalTransactionStateException::class.java)
    }

    @Test
    fun `트랜잭션 안의 lockForSync는 삭제된 계정에 null을, 활성 계정에 현재 sync_version을 준다`() {
        val active = service.createAnonymous()
        val deleted = service.createAnonymous()
        jdbc
            .sql("update account set status = 'deleted' where id = :id")
            .param("id", deleted.accountId)
            .update()
        jdbc
            .sql("update account set sync_version = 7 where id = :id")
            .param("id", active.accountId)
            .update()

        val activeVersion = transactions.execute { service.lockForSync(active.accountId) }
        val deletedVersion = transactions.execute { service.lockForSync(deleted.accountId) }

        assertThat(activeVersion).isEqualTo(7L)
        assertThat(deletedVersion).isNull()
    }

    @Test
    fun `advanceSyncVersion으로 적은 값을 syncVersionIfActive가 돌려준다`() {
        val created = service.createAnonymous()

        transactions.execute {
            service.lockForSync(created.accountId)
            service.advanceSyncVersion(created.accountId, 5)
        }

        assertThat(service.syncVersionIfActive(created.accountId)).isEqualTo(5L)
    }
}
