package com.routinefit.routine.ui

import com.routinefit.routine.Routine
import com.routinefit.routine.RoutineId
import com.routinefit.routine.Schedule
import com.routinefit.routine.SchedulePreset
import com.routinefit.routine.TargetCount
import com.routinefit.routine.Weekday
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Instant

class RoutineEditorStateTest {
    @Test
    fun newRoutineStartsBlankAndEveryDay() {
        val state = RoutineEditorState.new()

        assertEquals("", state.name)
        assertEquals(SchedulePreset.EVERY_DAY.days, state.days)
        assertNull(state.editingId)
    }

    @Test
    fun existingRoutineStartsWithItsNameAndDays() {
        val routine = routine("스트레칭", setOf(Weekday.MON, Weekday.WED))

        val state = RoutineEditorState.edit(routine)

        assertEquals("스트레칭", state.name)
        assertEquals(setOf(Weekday.MON, Weekday.WED), state.days)
        assertEquals(routine.id, state.editingId)
    }

    @Test
    fun toggleFlipsOnlyThatDay() {
        val state = RoutineEditorState.new()

        state.toggle(Weekday.MON)
        assertEquals(SchedulePreset.EVERY_DAY.days - Weekday.MON, state.days)

        state.toggle(Weekday.MON)
        assertEquals(SchedulePreset.EVERY_DAY.days, state.days)
    }

    @Test
    fun presetReplacesDays() {
        val state = RoutineEditorState.new()

        state.apply(SchedulePreset.WEEKEND)

        assertEquals(SchedulePreset.WEEKEND.days, state.days)
    }

    @Test
    fun presetSelectedOnlyWhenDaysEqual() {
        val state = RoutineEditorState.new()
        assertTrue(state.isSelected(SchedulePreset.EVERY_DAY))
        assertFalse(state.isSelected(SchedulePreset.WEEKDAYS))

        state.apply(SchedulePreset.WEEKDAYS)
        assertTrue(state.isSelected(SchedulePreset.WEEKDAYS))
        assertFalse(state.isSelected(SchedulePreset.EVERY_DAY))

        state.toggle(Weekday.SAT)
        assertFalse(state.isSelected(SchedulePreset.WEEKDAYS))
        assertFalse(state.isSelected(SchedulePreset.WEEKEND))
    }

    @Test
    fun blankNameCannotSave() {
        val state = RoutineEditorState.new()
        state.name = "   "

        assertFalse(state.canSave)
        assertNull(state.result())
    }

    @Test
    fun noDaysCannotSave() {
        val state = RoutineEditorState.new()
        state.name = "물 마시기"
        Weekday.entries.forEach { state.toggle(it) }

        assertTrue(state.days.isEmpty())
        assertFalse(state.canSave)
        assertNull(state.result())
    }

    @Test
    fun resultTrimsName() {
        val state = RoutineEditorState.new()
        state.name = "  물 마시기 \n"

        assertTrue(state.canSave)
        assertEquals(
            RoutineInput("물 마시기", Schedule.Weekdays(SchedulePreset.EVERY_DAY.days), TargetCount.DEFAULT),
            state.result(),
        )
    }

    @Test
    fun resultCarriesTargetCount() {
        val state = RoutineEditorState.new()
        state.name = "물 마시기"
        state.increment()
        state.increment()

        assertEquals(TargetCount(3), state.result()?.targetCount)
    }

    @Test
    fun targetCountStartsAtOneForNewRoutine() {
        assertEquals(TargetCount(1), RoutineEditorState.new().targetCount)
    }

    @Test
    fun targetCountStartsAtRoutineValueWhenEditing() {
        val state = RoutineEditorState.edit(routine("스트레칭", setOf(Weekday.MON), TargetCount(5)))

        assertEquals(TargetCount(5), state.targetCount)
    }

    @Test
    fun stepperStaysAtOneWhenDecrementingFromOne() {
        val state = RoutineEditorState.new()
        assertFalse(state.canDecrement)
        assertTrue(state.canIncrement)

        state.decrement()

        assertEquals(TargetCount(1), state.targetCount)
        state.increment()
        assertEquals(TargetCount(2), state.targetCount)
        assertTrue(state.canDecrement)
        state.decrement()
        assertEquals(TargetCount(1), state.targetCount)
    }

    @Test
    fun stepperStopsAtTwenty() {
        val state = RoutineEditorState.edit(routine("스트레칭", setOf(Weekday.MON), TargetCount(19)))
        assertTrue(state.canIncrement)

        state.increment()
        assertEquals(TargetCount(20), state.targetCount)
        assertFalse(state.canIncrement)
        assertTrue(state.canDecrement)

        state.increment()
        assertEquals(TargetCount(20), state.targetCount)
    }

    private fun routine(
        name: String,
        days: Set<Weekday>,
        targetCount: TargetCount = TargetCount.DEFAULT,
    ) = Routine(
        RoutineId("r1"),
        name,
        Schedule.Weekdays(days),
        targetCount,
        Instant.fromEpochSeconds(0),
        Instant.fromEpochSeconds(0),
    )
}
