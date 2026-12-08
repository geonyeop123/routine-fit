package com.routinefit.routine.ui

import com.routinefit.routine.Routine

fun routineRowDetail(routine: Routine): String {
    val count = routine.targetCount.value
    return if (count == 1) routine.schedule.label else "${routine.schedule.label} · 하루 ${count}회"
}
