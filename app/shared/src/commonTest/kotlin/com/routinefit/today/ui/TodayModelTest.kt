package com.routinefit.today.ui

import com.routinefit.routine.Routine
import com.routinefit.routine.RoutineId
import com.routinefit.routine.RoutineRepository
import com.routinefit.routine.Schedule
import com.routinefit.routine.TargetCount
import com.routinefit.routine.Weekday
import com.routinefit.today.DayRecord
import com.routinefit.today.DayRecordRepository
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.plus
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.time.Instant

@OptIn(ExperimentalCoroutinesApi::class)
class TodayModelTest {
    private class FakeRoutines(
        initial: List<Routine>,
    ) : RoutineRepository {
        val routines = MutableStateFlow(initial)

        override fun observe(): Flow<List<Routine>> = routines

        override suspend fun create(
            name: String,
            schedule: Schedule,
            targetCount: TargetCount,
        ): RoutineId = error("사용하지 않는다")

        override suspend fun update(
            id: RoutineId,
            name: String,
            schedule: Schedule,
            targetCount: TargetCount,
        ) = error("사용하지 않는다")

        override suspend fun delete(id: RoutineId) = error("사용하지 않는다")
    }

    private class FakeRecords : DayRecordRepository {
        val records = MutableStateFlow<List<DayRecord>>(emptyList())
        val checks = mutableListOf<Triple<RoutineId, LocalDate, TargetCount>>()
        val undos = mutableListOf<Triple<RoutineId, LocalDate, TargetCount>>()

        override fun observe(date: LocalDate): Flow<List<DayRecord>> = records.map { list -> list.filter { it.date == date } }

        override suspend fun check(
            routineId: RoutineId,
            date: LocalDate,
            target: TargetCount,
        ) {
            checks += Triple(routineId, date, target)
        }

        override suspend fun undo(
            routineId: RoutineId,
            date: LocalDate,
            target: TargetCount,
        ) {
            undos += Triple(routineId, date, target)
        }
    }

    private val monday = LocalDate(2026, 3, 9)
    private val tuesday = LocalDate(2026, 3, 10)
    private val epoch = Instant.fromEpochSeconds(0)

    private fun routine(
        id: String,
        days: Set<Weekday>,
        target: Int = 1,
    ) = Routine(RoutineId(id), id, Schedule.Weekdays(days), TargetCount(target), epoch, epoch)

    private fun record(
        id: String,
        date: LocalDate,
        target: Int,
        done: Int,
    ) = DayRecord(RoutineId(id), date, TargetCount(target), done, epoch)

    private fun TestScope.model(
        routines: FakeRoutines,
        records: FakeRecords,
        today: () -> LocalDate,
    ) = TodayModel(routines, records, today, backgroundScope + UnconfinedTestDispatcher(testScheduler))

    @Test
    fun itemsShowOnlyRoutinesScheduledTodayInOrder() =
        runTest {
            val routines =
                FakeRoutines(
                    listOf(
                        routine("월수", setOf(Weekday.MON, Weekday.WED)),
                        routine("화", setOf(Weekday.TUE)),
                        routine("매일", Weekday.entries.toSet()),
                    ),
                )
            val model = model(routines, FakeRecords()) { monday }

            val state = model.state.value
            assertEquals(monday, state.date)
            assertEquals(true, state.loaded)
            assertEquals(listOf("월수", "매일"), state.items.map { it.name })
        }

    @Test
    fun itemsReflectRecordCountsAndClear() =
        runTest {
            val everyDay = Weekday.entries.toSet()
            val routines = FakeRoutines(listOf(routine("a", everyDay, 3), routine("b", everyDay, 2), routine("c", everyDay, 2)))
            val records = FakeRecords()
            records.records.value = listOf(record("a", monday, 3, 2), record("b", monday, 2, 3))
            val model = model(routines, records) { monday }

            val items = model.state.value.items
            assertEquals(listOf(2, 2, 0), items.map { it.count })
            assertEquals(listOf(false, true, false), items.map { it.cleared })
            assertEquals(listOf(true, true, false), items.map { it.canUndo })
        }

    @Test
    fun actionCheckAndUndoUseScreenDateAndCurrentTarget() =
        runTest {
            val routines = FakeRoutines(listOf(routine("a", Weekday.entries.toSet(), 3)))
            val records = FakeRecords()
            val model = model(routines, records) { monday }
            val item =
                model.state.value.items
                    .single()

            model.check(item)
            model.undo(item)

            val expected = Triple(RoutineId("a"), monday, TargetCount(3))
            assertEquals(listOf(expected), records.checks)
            assertEquals(listOf(expected), records.undos)
        }

    @Test
    fun actionDayChangeAfterOneMinuteMovesToNextDate() =
        runTest {
            val routines =
                FakeRoutines(listOf(routine("월", setOf(Weekday.MON)), routine("화", setOf(Weekday.TUE))))
            var now = monday
            val model = model(routines, FakeRecords()) { now }
            assertEquals(
                listOf("월"),
                model.state.value.items
                    .map { it.name },
            )

            now = tuesday
            advanceTimeBy(60_000)
            runCurrent()

            assertEquals(tuesday, model.state.value.date)
            assertEquals(
                listOf("화"),
                model.state.value.items
                    .map { it.name },
            )
        }
}
