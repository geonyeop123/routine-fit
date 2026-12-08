package com.routinefit.today

import com.routinefit.routine.RoutineId
import com.routinefit.routine.TargetCount
import kotlinx.coroutines.flow.Flow
import kotlinx.datetime.LocalDate

interface DayRecordRepository {
    fun observe(date: LocalDate): Flow<List<DayRecord>>

    suspend fun check(
        routineId: RoutineId,
        date: LocalDate,
        target: TargetCount,
    )

    suspend fun undo(
        routineId: RoutineId,
        date: LocalDate,
        target: TargetCount,
    )
}
