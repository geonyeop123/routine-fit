package com.routinefit.today

import com.routinefit.routine.RoutineId
import com.routinefit.routine.TargetCount
import kotlinx.datetime.LocalDate
import kotlin.time.Instant

/** 루틴 하나의 하루 체크 기록. 목표 횟수는 그날 기준으로 굳는다. */
data class DayRecord(
    val routineId: RoutineId,
    val date: LocalDate,
    val targetCount: TargetCount,
    val doneCount: Int,
    val updatedAt: Instant,
)
