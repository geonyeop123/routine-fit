package com.routinefit.server.sync.domain

import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test
import java.time.Instant
import java.time.LocalDate
import java.util.UUID

class SyncMergeTest {
    private val accountId = UUID.randomUUID()
    private val routineId = UUID.randomUUID()
    private val t0 = Instant.parse("2026-01-01T00:00:00Z")
    private val earlier = t0.minusSeconds(60)
    private val later = t0.plusSeconds(60)
    private val day = LocalDate.parse("2026-01-01")

    private fun routine(
        name: String = "물 마시기",
        deletedOn: LocalDate? = null,
        clientUpdatedAt: Instant = t0,
        version: Long = 1,
    ) = SyncedRoutine(
        id = routineId,
        accountId = accountId,
        name = name,
        targetCount = 1,
        shortName = null,
        originalName = null,
        originalSchedule = null,
        originalTargetCount = null,
        completionMethod = CompletionMethod.MANUAL,
        deletedOn = deletedOn,
        clientUpdatedAt = clientUpdatedAt,
        version = version,
    )

    private fun schedule(
        days: Set<Int>,
        clientUpdatedAt: Instant = t0,
    ) = RoutineSchedule(
        routineId = routineId,
        accountId = accountId,
        effectiveFrom = day,
        schedule = WeeklySchedule(days),
        clientUpdatedAt = clientUpdatedAt,
        version = 1,
    )

    private fun record(
        count: Int,
        targetCount: Int = 3,
        clientUpdatedAt: Instant = t0,
        version: Long = 5,
    ) = DayRecord(
        accountId = accountId,
        routineId = routineId,
        date = day,
        targetCount = targetCount,
        count = count,
        clientUpdatedAt = clientUpdatedAt,
        version = version,
    )

    @Test
    fun `더 이른 루틴 수정은 null`() {
        assertThat(SyncMerge.routine(routine(), routine(name = "운동", clientUpdatedAt = earlier))).isNull()
    }

    @Test
    fun `더 늦은 루틴 수정은 값을 바꾼다`() {
        val merged = SyncMerge.routine(routine(), routine(name = "운동", clientUpdatedAt = later))

        assertThat(merged?.name).isEqualTo("운동")
        assertThat(merged?.clientUpdatedAt).isEqualTo(later)
    }

    @Test
    fun `값이 같으면 시각이 늦어도 null`() {
        assertThat(SyncMerge.routine(routine(), routine(clientUpdatedAt = later))).isNull()
    }

    @Test
    fun `삭제는 더 이른 시각이어도 이긴다`() {
        val merged = SyncMerge.routine(routine(), routine(name = "옛 이름", deletedOn = day, clientUpdatedAt = earlier))

        assertThat(merged?.deletedOn).isEqualTo(day)
        assertThat(merged?.name).isEqualTo("물 마시기")
        assertThat(merged?.clientUpdatedAt).isEqualTo(t0)
    }

    @Test
    fun `지운 루틴은 더 늦은 살아있음 수정으로 되살아나지 않고 이름은 바뀐다`() {
        val merged = SyncMerge.routine(routine(deletedOn = day), routine(name = "운동", clientUpdatedAt = later))

        assertThat(merged?.deletedOn).isEqualTo(day)
        assertThat(merged?.name).isEqualTo("운동")
    }

    @Test
    fun `두 삭제일 중 이른 날을 남긴다`() {
        val stored = routine(deletedOn = day.plusDays(3))

        assertThat(SyncMerge.routine(stored, routine(deletedOn = day, clientUpdatedAt = earlier))?.deletedOn).isEqualTo(day)
        assertThat(SyncMerge.routine(routine(deletedOn = day), routine(deletedOn = day.plusDays(3), clientUpdatedAt = later))).isNull()
    }

    @Test
    fun `주기는 더 늦고 다를 때만 바뀐다`() {
        val stored = schedule(setOf(1, 3, 5))

        assertThat(SyncMerge.schedule(stored, schedule(setOf(2, 4), clientUpdatedAt = later))?.schedule)
            .isEqualTo(WeeklySchedule(setOf(2, 4)))
        assertThat(SyncMerge.schedule(stored, schedule(setOf(2, 4), clientUpdatedAt = earlier))).isNull()
        assertThat(SyncMerge.schedule(stored, schedule(setOf(2, 4), clientUpdatedAt = t0))).isNull()
        assertThat(SyncMerge.schedule(stored, schedule(setOf(1, 3, 5), clientUpdatedAt = later))).isNull()
    }

    @Test
    fun `기준 버전이 같으면 더 작은 횟수도 그대로 쓴다`() {
        val merged = SyncMerge.record(record(count = 3), record(count = 1, clientUpdatedAt = earlier), baseVersion = 5)

        assertThat(merged?.count).isEqualTo(1)
        assertThat(merged?.targetCount).isEqualTo(3)
    }

    @Test
    fun `기준 버전이 다르면 횟수는 큰 값이고 목표 횟수는 늦은 쪽이다`() {
        val stored = record(count = 3, targetCount = 3)

        val laterIncoming = SyncMerge.record(stored, record(count = 1, targetCount = 5, clientUpdatedAt = later), baseVersion = 4)
        assertThat(laterIncoming?.count).isEqualTo(3)
        assertThat(laterIncoming?.targetCount).isEqualTo(5)
        assertThat(laterIncoming?.clientUpdatedAt).isEqualTo(later)

        val earlierIncoming = SyncMerge.record(stored, record(count = 4, targetCount = 5, clientUpdatedAt = earlier), baseVersion = 4)
        assertThat(earlierIncoming?.count).isEqualTo(4)
        assertThat(earlierIncoming?.targetCount).isEqualTo(3)
        assertThat(earlierIncoming?.clientUpdatedAt).isEqualTo(t0)
    }

    @Test
    fun `기준 버전이 달라도 합친 값이 같으면 null`() {
        assertThat(SyncMerge.record(record(count = 3), record(count = 2, targetCount = 5, clientUpdatedAt = earlier), baseVersion = 4))
            .isNull()
    }
}
