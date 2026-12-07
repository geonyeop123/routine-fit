package com.routinefit.routine

import kotlinx.coroutines.flow.Flow

interface RoutineRepository {
    fun observe(): Flow<List<Routine>>

    suspend fun create(
        name: String,
        schedule: Schedule,
    ): RoutineId

    suspend fun update(
        id: RoutineId,
        name: String,
        schedule: Schedule,
    )

    suspend fun delete(id: RoutineId)
}
