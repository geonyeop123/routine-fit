package com.routinefit.routine

import com.routinefit.routine.data.ScheduleCodec
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

class ScheduleTest {
    private fun label(vararg days: Weekday) = Schedule.Weekdays(days.toSet()).label

    @Test
    fun presetsHoldTheirDays() {
        assertEquals(Weekday.entries.toSet(), SchedulePreset.EVERY_DAY.days)
        assertEquals(
            setOf(Weekday.MON, Weekday.TUE, Weekday.WED, Weekday.THU, Weekday.FRI),
            SchedulePreset.WEEKDAYS.days,
        )
        assertEquals(setOf(Weekday.SAT, Weekday.SUN), SchedulePreset.WEEKEND.days)
        assertEquals(listOf("매일", "평일", "주말"), SchedulePreset.entries.map { it.label })
    }

    @Test
    fun labelsNamePresetsAndListDays() {
        assertEquals("매일", Schedule.Weekdays(SchedulePreset.EVERY_DAY.days).label)
        assertEquals("평일", Schedule.Weekdays(SchedulePreset.WEEKDAYS.days).label)
        assertEquals("주말", Schedule.Weekdays(SchedulePreset.WEEKEND.days).label)
        assertEquals("월·수·금", label(Weekday.FRI, Weekday.MON, Weekday.WED))
        assertEquals("화", label(Weekday.TUE))
        assertEquals("월·일", label(Weekday.SUN, Weekday.MON))
    }

    @Test
    fun sixDaysWithoutSundayAreListed() {
        val days = Weekday.entries.filter { it != Weekday.SUN }.toTypedArray()
        assertEquals("월·화·수·목·금·토", label(*days))
    }

    @Test
    fun emptyDaysAreRejected() {
        assertFailsWith<IllegalArgumentException> { Schedule.Weekdays(emptySet()) }
    }

    @Test
    fun weekdayFromIso() {
        assertEquals(Weekday.MON, Weekday.fromIso(1))
        assertEquals(Weekday.SUN, Weekday.fromIso(7))
        assertFailsWith<IllegalArgumentException> { Weekday.fromIso(8) }
        assertFailsWith<IllegalArgumentException> { Weekday.fromIso(0) }
    }

    @Test
    fun codecRoundTripsPresetsAndMonWedFri() {
        val schedules =
            SchedulePreset.entries.map { Schedule.Weekdays(it.days) } +
                Schedule.Weekdays(setOf(Weekday.MON, Weekday.WED, Weekday.FRI))
        for (s in schedules) {
            assertEquals(s, ScheduleCodec.decode(ScheduleCodec.type(s), ScheduleCodec.days(s)))
        }
    }

    @Test
    fun codecStoresIsoNumbersAscending() {
        val s = Schedule.Weekdays(setOf(Weekday.FRI, Weekday.MON, Weekday.WED))
        assertEquals("weekdays", ScheduleCodec.type(s))
        assertEquals("1,3,5", ScheduleCodec.days(s))
    }

    @Test
    fun codecRejectsUnknownType() {
        assertFailsWith<IllegalArgumentException> { ScheduleCodec.decode("times_per_week", "3") }
    }

    @Test
    fun codecRejectsEmptyWeekdays() {
        assertFailsWith<IllegalArgumentException> { ScheduleCodec.decode("weekdays", "") }
    }
}
