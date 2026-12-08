package com.routinefit.server.event

import com.routinefit.server.support.IntegrationTest
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.jdbc.core.simple.JdbcClient
import java.math.BigDecimal
import java.time.LocalDate
import java.util.UUID

class RetentionQueryTest(
    @Autowired private val jdbc: JdbcClient,
) : IntegrationTest() {
    private val fixture = RetentionFixture(jdbc)

    @BeforeEach
    fun clearEvents() {
        jdbc.sql("truncate event").update()
    }

    private fun rowOf(
        rows: List<Map<String, Any?>>,
        cohort: LocalDate,
    ): Map<String, Any?> = rows.single { it.cohortDate() == cohort }

    @Test
    fun `코호트는 계정의 가장 이른 first_open 날짜이고 두 번째 first_open은 새 코호트를 만들지 않는다`() {
        val c = fixture.today().minusDays(40)
        val account = UUID.randomUUID()
        // 늦은 날짜를 먼저 넣어도 occurred_at이 이른 쪽이 코호트다
        fixture.insertEvent(account, "first_open", c.plusDays(3))
        fixture.insertEvent(account, "first_open", c)

        val rows = fixture.retention()

        assertThat(rows).hasSize(1)
        assertThat(rows.single().cohortDate()).isEqualTo(c)
        assertThat(rows.single()["users"]).isEqualTo(1L)
    }

    @Test
    fun `Dn은 코호트+N일에 app_active나 routine_checked가 있는 계정만 센다`() {
        val c = fixture.today().minusDays(40)
        val accounts = List(4) { UUID.randomUUID() }
        accounts.forEach { fixture.insertEvent(it, "first_open", c) }
        // 0번: D1 O, D7 O(routine_checked), D30 O
        fixture.insertEvent(accounts[0], "app_active", c.plusDays(1))
        fixture.insertEvent(accounts[0], "routine_checked", c.plusDays(7))
        fixture.insertEvent(accounts[0], "app_active", c.plusDays(30))
        // 1번: D1 X(c+2만 활동)
        fixture.insertEvent(accounts[1], "app_active", c.plusDays(2))
        // 2번: D7 X(c+6, c+8만 활동)
        fixture.insertEvent(accounts[2], "app_active", c.plusDays(6))
        fixture.insertEvent(accounts[2], "app_active", c.plusDays(8))
        // 3번: 활동 없음

        val row = rowOf(fixture.retention(), c)

        assertThat(row["users"]).isEqualTo(4L)
        assertThat(row["d1_users"]).isEqualTo(1L)
        assertThat(row["d1_rate"]).isEqualTo(BigDecimal("25.0"))
        assertThat(row["d7_users"]).isEqualTo(1L)
        assertThat(row["d7_rate"]).isEqualTo(BigDecimal("25.0"))
        assertThat(row["d30_users"]).isEqualTo(1L)
        assertThat(row["d30_rate"]).isEqualTo(BigDecimal("25.0"))
    }

    @Test
    fun `코호트+N일이 끝나지 않았으면 그 칸은 null이다`() {
        val today = fixture.today()
        fixture.insertEvent(UUID.randomUUID(), "first_open", today.minusDays(1))
        fixture.insertEvent(UUID.randomUUID(), "first_open", today.minusDays(2))

        val rows = fixture.retention()
        val freshRow = rowOf(rows, today.minusDays(1))
        val olderRow = rowOf(rows, today.minusDays(2))

        // 코호트+1 = 오늘은 가장 늦은 시간대에서 아직 끝나지 않았다
        assertThat(freshRow["d1_users"]).isNull()
        assertThat(freshRow["d1_rate"]).isNull()
        assertThat(freshRow["users"]).isEqualTo(1L)
        // 코호트+1 = 어제는 확정이고 D7·D30은 아직이다
        assertThat(olderRow["d1_users"]).isEqualTo(0L)
        assertThat(olderRow["d1_rate"]).isEqualTo(BigDecimal("0.0"))
        assertThat(olderRow["d7_users"]).isNull()
        assertThat(olderRow["d7_rate"]).isNull()
        assertThat(olderRow["d30_users"]).isNull()
    }

    @Test
    fun `다른 이벤트 이름은 활동일로 세지 않는다`() {
        val c = fixture.today().minusDays(40)
        val account = UUID.randomUUID()
        fixture.insertEvent(account, "first_open", c)
        fixture.insertEvent(account, "routine_created", c.plusDays(1))

        val row = rowOf(fixture.retention(), c)

        assertThat(row["d1_users"]).isEqualTo(0L)
    }
}
