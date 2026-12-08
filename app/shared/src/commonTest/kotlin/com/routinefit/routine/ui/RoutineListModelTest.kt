package com.routinefit.routine.ui

import com.routinefit.routine.Routine
import com.routinefit.routine.RoutineId
import com.routinefit.routine.RoutineRepository
import com.routinefit.routine.Schedule
import com.routinefit.routine.SchedulePreset
import com.routinefit.routine.TargetCount
import com.routinefit.routine.Weekday
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.plus
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue
import kotlin.time.Instant

@OptIn(ExperimentalCoroutinesApi::class)
class RoutineListModelTest {
    private data class UpdateCall(
        val id: RoutineId,
        val name: String,
        val schedule: Schedule,
        val targetCount: TargetCount,
    )

    private class FakeRepository(
        initial: List<Routine> = emptyList(),
    ) : RoutineRepository {
        val routines = MutableStateFlow(initial)
        val creates = mutableListOf<Triple<String, Schedule, TargetCount>>()
        val updates = mutableListOf<UpdateCall>()
        val deletes = mutableListOf<RoutineId>()

        override fun observe(): Flow<List<Routine>> = routines

        override suspend fun create(
            name: String,
            schedule: Schedule,
            targetCount: TargetCount,
        ): RoutineId {
            creates += Triple(name, schedule, targetCount)
            return RoutineId("new")
        }

        override suspend fun update(
            id: RoutineId,
            name: String,
            schedule: Schedule,
            targetCount: TargetCount,
        ) {
            updates += UpdateCall(id, name, schedule, targetCount)
        }

        override suspend fun delete(id: RoutineId) {
            deletes += id
        }
    }

    private val existing =
        Routine(
            RoutineId("r1"),
            "스트레칭",
            Schedule.Weekdays(setOf(Weekday.MON, Weekday.WED)),
            TargetCount.DEFAULT,
            Instant.fromEpochSeconds(0),
            Instant.fromEpochSeconds(0),
        )

    private fun TestScope.model(repo: FakeRepository) = RoutineListModel(repo, backgroundScope + UnconfinedTestDispatcher(testScheduler))

    @Test
    fun exposesRepositoryListAndEmptyState() =
        runTest {
            val repo = FakeRepository()
            val model = model(repo)

            assertTrue(model.state.value.loaded)
            assertTrue(
                model.state.value.routines
                    .isEmpty(),
            )

            repo.routines.value = listOf(existing)
            assertEquals(listOf(existing), model.state.value.routines)
        }

    @Test
    fun saveNewCallsCreateOnceAndCloses() =
        runTest {
            val repo = FakeRepository()
            val model = model(repo)

            model.openNew()
            val editor = checkNotNull(model.editor)
            editor.name = " 물 마시기 "
            model.save()

            assertEquals(1, repo.creates.size)
            assertEquals("물 마시기", repo.creates.single().first)
            assertEquals(Schedule.Weekdays(SchedulePreset.EVERY_DAY.days), repo.creates.single().second)
            assertTrue(model.editor == null)
        }

    @Test
    fun openExistingThenSaveCallsUpdate() =
        runTest {
            val repo = FakeRepository(listOf(existing))
            val model = model(repo)

            model.open(existing)
            val editor = checkNotNull(model.editor)
            assertEquals("스트레칭", editor.name)
            assertEquals(setOf(Weekday.MON, Weekday.WED), editor.days)
            editor.name = "요가"
            model.save()

            val update = repo.updates.single()
            assertEquals(existing.id, update.id)
            assertEquals("요가", update.name)
            assertEquals(Schedule.Weekdays(setOf(Weekday.MON, Weekday.WED)), update.schedule)
            assertTrue(repo.creates.isEmpty())
            assertTrue(model.editor == null)
        }

    @Test
    fun saveNewPassesTargetCount() =
        runTest {
            val repo = FakeRepository()
            val model = model(repo)
            model.openNew()
            val editor = checkNotNull(model.editor)
            editor.name = "물 마시기"
            repeat(3) { editor.increment() }

            model.save()

            assertEquals(TargetCount(4), repo.creates.single().third)
        }

    @Test
    fun saveExistingPassesTargetCount() =
        runTest {
            val repo = FakeRepository(listOf(existing))
            val model = model(repo)
            model.open(existing)
            val editor = checkNotNull(model.editor)
            repeat(6) { editor.increment() }

            model.save()

            assertEquals(TargetCount(7), repo.updates.single().targetCount)
        }

    @Test
    fun deleteWaitsForConfirmThenDeletesAndCloses() =
        runTest {
            val repo = FakeRepository(listOf(existing))
            val model = model(repo)
            model.open(existing)

            model.requestDelete()
            assertTrue(model.confirmingDelete)
            assertTrue(repo.deletes.isEmpty())

            model.confirmDelete()
            assertEquals(listOf(existing.id), repo.deletes)
            assertTrue(model.editor == null)
            assertFalse(model.confirmingDelete)
        }

    @Test
    fun cancelDeleteKeepsSheetOpen() =
        runTest {
            val repo = FakeRepository(listOf(existing))
            val model = model(repo)
            model.open(existing)

            model.requestDelete()
            model.cancelDelete()

            assertFalse(model.confirmingDelete)
            assertNotNull(model.editor)
            assertTrue(repo.deletes.isEmpty())
        }

    @Test
    fun dismissClosesEditorWithoutWriting() =
        runTest {
            val repo = FakeRepository(listOf(existing))
            val model = model(repo)
            model.open(existing)

            model.dismiss()

            assertTrue(model.editor == null)
            assertTrue(repo.creates.isEmpty())
            assertTrue(repo.updates.isEmpty())
            assertTrue(repo.deletes.isEmpty())
        }

    @Test
    fun requestDeleteOnNewRoutineIsIgnored() =
        runTest {
            val model = model(FakeRepository())
            model.openNew()

            model.requestDelete()

            assertFalse(model.confirmingDelete)
        }
}
