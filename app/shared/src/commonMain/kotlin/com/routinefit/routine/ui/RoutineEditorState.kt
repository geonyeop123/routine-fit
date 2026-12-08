package com.routinefit.routine.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.routinefit.routine.Routine
import com.routinefit.routine.RoutineId
import com.routinefit.routine.Schedule
import com.routinefit.routine.SchedulePreset
import com.routinefit.routine.Weekday

data class RoutineInput(
    val name: String,
    val schedule: Schedule,
)

class RoutineEditorState private constructor(
    val editingId: RoutineId?,
    initialName: String,
    initialDays: Set<Weekday>,
) {
    var name: String by mutableStateOf(initialName)

    var days: Set<Weekday> by mutableStateOf(initialDays)
        private set

    fun toggle(day: Weekday) {
        days = if (day in days) days - day else days + day
    }

    fun apply(preset: SchedulePreset) {
        days = preset.days
    }

    fun isSelected(preset: SchedulePreset): Boolean = days == preset.days

    val canSave: Boolean
        get() = name.isNotBlank() && days.isNotEmpty()

    fun result(): RoutineInput? = if (canSave) RoutineInput(name.trim(), Schedule.Weekdays(days)) else null

    companion object {
        fun new(): RoutineEditorState = RoutineEditorState(null, "", SchedulePreset.EVERY_DAY.days)

        fun edit(routine: Routine): RoutineEditorState = RoutineEditorState(routine.id, routine.name, routine.schedule.toDays())

        private fun Schedule.toDays(): Set<Weekday> =
            when (this) {
                is Schedule.Weekdays -> days
            }
    }
}
