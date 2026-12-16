package com.routinefit.today.data

import app.cash.sqldelight.coroutines.asFlow
import app.cash.sqldelight.coroutines.mapToList
import com.routinefit.data.db.RoutineFitDatabase
import com.routinefit.routine.RoutineId
import com.routinefit.routine.TargetCount
import com.routinefit.rule.countAfterCheck
import com.routinefit.rule.countAfterUndo
import com.routinefit.today.DayRecord
import com.routinefit.today.DayRecordRepository
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import kotlinx.datetime.LocalDate
import kotlin.time.Clock
import kotlin.time.Instant
import com.routinefit.data.db.Day_record as DayRecordRow

class SqlDelightDayRecordRepository(
    db: RoutineFitDatabase,
    private val clock: Clock,
    private val dispatcher: CoroutineDispatcher,
) : DayRecordRepository {
    private val queries = db.dayRecordQueries

    override fun observe(date: LocalDate): Flow<List<DayRecord>> =
        queries
            .selectByDate(date.toString())
            .asFlow()
            .mapToList(dispatcher)
            .map { rows -> rows.map { it.toModel() } }

    override suspend fun check(
        routineId: RoutineId,
        date: LocalDate,
        target: TargetCount,
    ) {
        write(routineId, date, target, createIfMissing = true, ::countAfterCheck)
    }

    override suspend fun undo(
        routineId: RoutineId,
        date: LocalDate,
        target: TargetCount,
    ) {
        write(routineId, date, target, createIfMissing = false, ::countAfterUndo)
    }

    private suspend fun write(
        routineId: RoutineId,
        date: LocalDate,
        target: TargetCount,
        createIfMissing: Boolean,
        next: (done: Int, target: Int) -> Int,
    ) {
        withContext(dispatcher) {
            queries.transaction {
                val current = queries.selectOne(routineId.value, date.toString()).executeAsOneOrNull()
                if (current != null || createIfMissing) {
                    queries.upsert(
                        routine_id = routineId.value,
                        date = date.toString(),
                        target_count = target.value.toLong(),
                        done_count = next((current?.done_count ?: 0L).toInt(), target.value).toLong(),
                        client_updated_at = clock.now().toEpochMilliseconds(),
                    )
                }
            }
        }
    }

    private fun DayRecordRow.toModel() =
        DayRecord(
            routineId = RoutineId(routine_id),
            date = LocalDate.parse(date),
            targetCount = TargetCount(target_count.toInt()),
            doneCount = done_count.toInt(),
            updatedAt = Instant.fromEpochMilliseconds(client_updated_at),
        )
}
