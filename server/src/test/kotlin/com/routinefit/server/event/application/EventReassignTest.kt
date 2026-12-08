package com.routinefit.server.event.application

import com.routinefit.server.event.RetentionFixture
import com.routinefit.server.event.cohortDate
import com.routinefit.server.support.IntegrationTest
import org.assertj.core.api.Assertions.assertThat
import org.assertj.core.api.Assertions.assertThatThrownBy
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.jdbc.core.simple.JdbcClient
import org.springframework.transaction.IllegalTransactionStateException
import org.springframework.transaction.support.TransactionTemplate
import java.util.UUID

class EventReassignTest(
    @Autowired private val service: EventService,
    @Autowired private val jdbc: JdbcClient,
    @Autowired private val transactions: TransactionTemplate,
) : IntegrationTest() {
    private val fixture = RetentionFixture(jdbc)

    @BeforeEach
    fun clearEvents() {
        jdbc.sql("truncate event").update()
    }

    @Test
    fun `다시 설치한 계정의 이벤트를 옮기면 원래 코호트가 유지되고 새 코호트가 생기지 않는다`() {
        val c = fixture.today().minusDays(40)
        val a1 = UUID.randomUUID()
        val a2 = UUID.randomUUID()
        fixture.insertEvent(a1, "first_open", c)
        fixture.insertEvent(a2, "first_open", c.plusDays(5))
        fixture.insertEvent(a2, "app_active", c.plusDays(7))

        // 호출자(#9)처럼 트랜잭션을 열고 그 안에서 부른다
        val moved = transactions.execute { service.reassignAccount(a2, a1) }

        assertThat(moved).isEqualTo(2)
        val rows = fixture.retention()
        assertThat(rows).hasSize(1)
        val row = rows.single()
        assertThat(row.cohortDate()).isEqualTo(c)
        assertThat(row["users"]).isEqualTo(1L)
        assertThat(row["d7_users"]).isEqualTo(1L)
    }

    @Test
    fun `트랜잭션 밖에서 부르면 옮기지 않고 예외를 던진다`() {
        val from = UUID.randomUUID()
        fixture.insertEvent(from, "first_open", fixture.today().minusDays(3))

        // 혼자 커밋하면 계정 잠금이 옮기기 전에 풀리므로 호출자의 트랜잭션을 반드시 요구한다
        assertThatThrownBy { service.reassignAccount(from, UUID.randomUUID()) }
            .isInstanceOf(IllegalTransactionStateException::class.java)
        assertThat(countByAccount(from)).isEqualTo(1)
    }

    private fun countByAccount(accountId: UUID): Long =
        jdbc
            .sql("select count(*) from event where account_id = :id")
            .param("id", accountId)
            .query(Long::class.javaObjectType)
            .single()
}
