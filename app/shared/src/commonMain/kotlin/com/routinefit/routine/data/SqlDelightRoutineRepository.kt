package com.routinefit.routine.data

import app.cash.sqldelight.coroutines.asFlow
import app.cash.sqldelight.coroutines.mapToList
import com.routinefit.data.db.RoutineFitDatabase
import com.routinefit.routine.Routine
import com.routinefit.routine.RoutineId
import com.routinefit.routine.RoutineRepository
import com.routinefit.routine.Schedule
import com.routinefit.routine.TargetCount
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import kotlinx.datetime.LocalDate
import kotlin.time.Clock
import kotlin.time.Instant
import kotlin.uuid.ExperimentalUuidApi
import kotlin.uuid.Uuid
import com.routinefit.data.db.Routine as RoutineRow

class SqlDelightRoutineRepository(
    private val db: RoutineFitDatabase,
    private val clock: Clock,
    private val dispatcher: CoroutineDispatcher,
    private val today: () -> LocalDate,
) : RoutineRepository {
    private val queries = db.routineQueries
    private val dayRecordQueries = db.dayRecordQueries

    override fun observe(): Flow<List<Routine>> =
        queries
            .selectActive()
            .asFlow()
            .mapToList(dispatcher)
            .map { rows -> rows.map { it.toModel() } }

    @OptIn(ExperimentalUuidApi::class)
    override suspend fun create(
        name: String,
        schedule: Schedule,
        targetCount: TargetCount,
    ): RoutineId =
        withContext(dispatcher) {
            val now = clock.now()
            val id = Uuid.generateV7NonMonotonicAt(now).toString()
            queries.insert(
                id = id,
                name = name,
                schedule_type = ScheduleCodec.type(schedule),
                schedule_days = ScheduleCodec.days(schedule),
                created_at = now.toEpochMilliseconds(),
                client_updated_at = now.toEpochMilliseconds(),
                target_count = targetCount.value.toLong(),
            )
            RoutineId(id)
        }

    override suspend fun update(
        id: RoutineId,
        name: String,
        schedule: Schedule,
        targetCount: TargetCount,
    ) {
        withContext(dispatcher) {
            val now = clock.now().toEpochMilliseconds()
            db.transaction {
                queries.update(
                    name = name,
                    schedule_type = ScheduleCodec.type(schedule),
                    schedule_days = ScheduleCodec.days(schedule),
                    target_count = targetCount.value.toLong(),
                    client_updated_at = now,
                    id = id.value,
                )
                // 오늘 기록의 목표만 맞춘다. 지난 날 기록은 그날 기준으로 굳어 있다.
                dayRecordQueries.updateTarget(
                    target_count = targetCount.value.toLong(),
                    client_updated_at = now,
                    routine_id = id.value,
                    date = today().toString(),
                    target_count_ = targetCount.value.toLong(),
                )
            }
        }
    }

    override suspend fun delete(id: RoutineId) {
        withContext(dispatcher) {
            queries.markDeleted(client_updated_at = clock.now().toEpochMilliseconds(), id = id.value)
        }
    }

    private fun RoutineRow.toModel() =
        Routine(
            id = RoutineId(id),
            name = name,
            schedule = ScheduleCodec.decode(schedule_type, schedule_days),
            targetCount = TargetCount(target_count.toInt()),
            createdAt = Instant.fromEpochMilliseconds(created_at),
            updatedAt = Instant.fromEpochMilliseconds(client_updated_at),
        )
}
