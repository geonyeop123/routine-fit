package com.routinefit.server.sync

import com.routinefit.server.support.IntegrationTest
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.jdbc.core.simple.JdbcClient
import java.math.BigDecimal

class MissRateQueryTest(
    @Autowired private val jdbc: JdbcClient,
) : IntegrationTest() {
    private val fixture = MissRateFixture(jdbc)
    private val everyDay = listOf(1, 2, 3, 4, 5, 6, 7)

    @BeforeEach
    fun clearSync() {
        fixture.clear()
    }

    @Test
    fun `주기를 나중에 바꿔도 그 전 날짜의 예정 수는 그대로다`() {
        val today = fixture.today()
        val account = fixture.insertAccount()
        val routine = fixture.insertRoutine(account)
        fixture.insertSchedule(account, routine, today.minusDays(10), everyDay)
        // 5일 전부터는 3일 전의 요일에만 예정이다(5일 구간 안에 그 요일은 하루뿐)
        fixture.insertSchedule(account, routine, today.minusDays(5), listOf(today.minusDays(3).dayOfWeek.value))

        val rows = fixture.missRate()

        assertThat(rows.map { it.date() })
            .containsExactlyElementsOf((10 downTo 6).map { today.minusDays(it.toLong()) } + today.minusDays(3))
        assertThat(rows.map { it["scheduled"] }).containsOnly(1L)
    }

    @Test
    fun `지운 루틴은 deleted_on부터 예정에서 빠지고 그 전 날짜는 남는다`() {
        val today = fixture.today()
        val account = fixture.insertAccount()
        val routine = fixture.insertRoutine(account, deletedOn = today.minusDays(4))
        fixture.insertSchedule(account, routine, today.minusDays(8), everyDay)

        val rows = fixture.missRate()

        assertThat(rows.map { it.date() }).containsExactlyElementsOf((8 downTo 5).map { today.minusDays(it.toLong()) })
    }

    @Test
    fun `루틴 시작 전 날짜는 세지 않는다`() {
        val today = fixture.today()
        val account = fixture.insertAccount()
        val routine = fixture.insertRoutine(account)
        fixture.insertSchedule(account, routine, today.minusDays(3), everyDay)

        val rows = fixture.missRate()

        assertThat(rows.map { it.date() }).containsExactlyElementsOf((3 downTo 1).map { today.minusDays(it.toLong()) })
    }

    @Test
    fun `count가 target_count보다 작으면 놓침, 같거나 크면 완료로 센다`() {
        val day = fixture.today().minusDays(2)
        val account = fixture.insertAccount()
        val done = fixture.insertRoutine(account, targetCount = 2)
        val partial = fixture.insertRoutine(account, targetCount = 2)
        fixture.insertSchedule(account, done, day, everyDay)
        fixture.insertSchedule(account, partial, day, everyDay)
        fixture.insertRecord(account, done, day, targetCount = 2, count = 3)
        fixture.insertRecord(account, partial, day, targetCount = 2, count = 1)

        val row = fixture.missRate().single { it.date() == day }

        assertThat(row["scheduled"]).isEqualTo(2L)
        assertThat(row["missed"]).isEqualTo(1L)
        assertThat(row["miss_rate"]).isEqualTo(BigDecimal("50.0"))
    }

    @Test
    fun `기록이 없는 예정일은 놓침이다`() {
        val day = fixture.today().minusDays(1)
        val account = fixture.insertAccount()
        val routine = fixture.insertRoutine(account)
        fixture.insertSchedule(account, routine, day, everyDay)

        val row = fixture.missRate().single()

        assertThat(row.date()).isEqualTo(day)
        assertThat(row["scheduled"]).isEqualTo(1L)
        assertThat(row["missed"]).isEqualTo(1L)
        assertThat(row["miss_rate"]).isEqualTo(BigDecimal("100.0"))
    }

    @Test
    fun `지운 계정과 UTC-12 기준 오늘 이후 날짜는 빠진다`() {
        val today = fixture.today()
        val live = fixture.insertAccount()
        val gone = fixture.insertAccount(status = "deleted")
        listOf(live, gone).forEach {
            val routine = fixture.insertRoutine(it)
            fixture.insertSchedule(it, routine, today.minusDays(2), everyDay)
        }

        val rows = fixture.missRate()

        // 오늘 날짜는 일정이 있어도 아직 확정이 아니라서 없다
        assertThat(rows.map { it.date() }).containsExactly(today.minusDays(2), today.minusDays(1))
        assertThat(rows.map { it["scheduled"] }).containsOnly(1L)
    }
}
