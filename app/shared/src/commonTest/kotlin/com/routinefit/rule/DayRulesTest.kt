package com.routinefit.rule

import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlin.time.Instant

class DayRulesTest {
    private val seoul = TimeZone.of("Asia/Seoul")

    @Test
    fun logicalDateBeforeDayStartIsPreviousDate() {
        val now = Instant.parse("2026-03-10T03:59:00+09:00")
        assertEquals(LocalDate(2026, 3, 9), logicalDate(now, seoul, 4))
    }

    @Test
    fun logicalDateAtDayStartIsSameDate() {
        val now = Instant.parse("2026-03-10T04:00:00+09:00")
        assertEquals(LocalDate(2026, 3, 10), logicalDate(now, seoul, 4))
    }

    @Test
    fun logicalDateUsesLocalHourOnDstChangeDay() {
        val newYork = TimeZone.of("America/New_York")
        assertEquals(
            LocalDate(2026, 3, 7),
            logicalDate(Instant.parse("2026-03-08T03:30:00-04:00"), newYork, 4),
        )
        assertEquals(
            LocalDate(2026, 3, 8),
            logicalDate(Instant.parse("2026-03-08T04:00:00-04:00"), newYork, 4),
        )
    }

    @Test
    fun isScheduledOnIncludedWeekday() {
        assertTrue(isScheduledOn(setOf(1, 3), LocalDate(2026, 3, 9)))
    }

    @Test
    fun isScheduledOnExcludedWeekday() {
        assertFalse(isScheduledOn(setOf(1, 3), LocalDate(2026, 3, 10)))
    }

    @Test
    fun countAfterCheckAddsOneUpToTarget() {
        assertEquals(1, countAfterCheck(0, 1))
        assertEquals(3, countAfterCheck(2, 3))
        assertEquals(3, countAfterCheck(3, 3))
    }

    @Test
    fun countAfterUndoRemovesOneFromVisibleCount() {
        assertEquals(2, countAfterUndo(3, 3))
        assertEquals(0, countAfterUndo(0, 3))
        assertEquals(1, countAfterUndo(3, 2))
    }

    @Test
    fun countIsClearedAtOrAboveTarget() {
        assertTrue(isCleared(2, 2))
        assertFalse(isCleared(1, 2))
        assertTrue(isCleared(3, 2))
        assertEquals(2, visibleCount(3, 2))
    }
}
