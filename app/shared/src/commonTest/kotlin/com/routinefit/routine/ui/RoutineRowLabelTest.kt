package com.routinefit.routine.ui

import com.routinefit.routine.Routine
import com.routinefit.routine.RoutineId
import com.routinefit.routine.Schedule
import com.routinefit.routine.SchedulePreset
import com.routinefit.routine.TargetCount
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.time.Instant

class RoutineRowLabelTest {
    private val schedule = Schedule.Weekdays(SchedulePreset.EVERY_DAY.days)

    private fun routine(count: Int) =
        Routine(
            RoutineId("r1"),
            "물 마시기",
            schedule,
            TargetCount(count),
            Instant.fromEpochSeconds(0),
            Instant.fromEpochSeconds(0),
        )

    @Test
    fun showsScheduleOnlyForOne() {
        assertEquals(schedule.label, routineRowDetail(routine(1)))
    }

    @Test
    fun appendsDailyCountAboveOne() {
        assertEquals("${schedule.label} · 하루 3회", routineRowDetail(routine(3)))
    }
}
