package com.routinefit.server.account.application

import com.routinefit.server.support.IntegrationTest
import org.assertj.core.api.Assertions.assertThat
import org.assertj.core.api.Assertions.assertThatThrownBy
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.transaction.IllegalTransactionStateException
import org.springframework.transaction.support.TransactionTemplate

// 계정 행 잠금은 부른 쪽 트랜잭션이 끝날 때까지 이어져야 뜻이 있다. 혼자 커밋해 바로 풀리는 호출을 막는다
class AccountLockContractTest(
    @Autowired private val service: AccountService,
    @Autowired private val transactions: TransactionTemplate,
) : IntegrationTest() {
    @Test
    fun `트랜잭션 밖에서 공유 잠금을 부르면 예외를 던진다`() {
        val created = service.createAnonymous()

        assertThatThrownBy { service.lockIfActive(created.accountId) }
            .isInstanceOf(IllegalTransactionStateException::class.java)
    }

    @Test
    fun `트랜잭션 밖에서 옮기기 잠금을 부르면 예외를 던진다`() {
        val created = service.createAnonymous()

        assertThatThrownBy { service.lockForMove(created.accountId) }
            .isInstanceOf(IllegalTransactionStateException::class.java)
    }

    @Test
    fun `트랜잭션 안에서는 같은 계정을 두 번 잠가도 기다리지 않는다`() {
        val created = service.createAnonymous()

        val active =
            transactions.execute {
                service.lockForMove(created.accountId)
                service.lockForMove(created.accountId)
                service.lockIfActive(created.accountId)
            }

        assertThat(active).isTrue()
    }
}
