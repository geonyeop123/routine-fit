package com.routinefit.routine.data

import app.cash.sqldelight.driver.jdbc.sqlite.JdbcSqliteDriver
import com.routinefit.data.db.RoutineFitDatabase
import com.routinefit.routine.Schedule
import com.routinefit.routine.SchedulePreset
import com.routinefit.routine.Weekday
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import java.io.File
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.time.Clock
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant

class SqlDelightRoutineRepositoryTest {
    private class FakeClock(
        var current: Instant,
    ) : Clock {
        override fun now(): Instant = current
    }

    private val start = Instant.fromEpochMilliseconds(1_700_000_000_000)
    private val clock = FakeClock(start)
    private lateinit var file: File
    private val openDrivers = mutableListOf<JdbcSqliteDriver>()

    @BeforeTest
    fun setUp() {
        file = File.createTempFile("routinefit", ".db")
    }

    @AfterTest
    fun tearDown() {
        openDrivers.forEach { it.close() }
        file.delete()
    }

    private fun openDb(create: Boolean): RoutineFitDatabase {
        val driver = JdbcSqliteDriver("jdbc:sqlite:$file")
        openDrivers += driver
        if (create) RoutineFitDatabase.Schema.create(driver)
        return RoutineFitDatabase(driver)
    }

    private fun TestScope.repo(db: RoutineFitDatabase) = SqlDelightRoutineRepository(db, clock, StandardTestDispatcher(testScheduler))

    private val mwf = Schedule.Weekdays(setOf(Weekday.MON, Weekday.WED, Weekday.FRI))

    @Test
    fun createShowsRoutineWithUuidV7AndClockTimes() =
        runTest {
            val repo = repo(openDb(create = true))
            val id = repo.create("스트레칭", mwf)

            val routine = repo.observe().first().single()
            assertEquals(id, routine.id)
            assertEquals("스트레칭", routine.name)
            assertEquals(mwf, routine.schedule)
            assertEquals(start, routine.createdAt)
            assertEquals(start, routine.updatedAt)
            assertEquals('7', id.value[14], "UUID 버전 7이어야 한다: ${id.value}")
            assertEquals(36, id.value.length)
        }

    @Test
    fun updateChangesFieldsButKeepsCreatedAt() =
        runTest {
            val repo = repo(openDb(create = true))
            val id = repo.create("스트레칭", mwf)
            clock.current = start + 5.seconds
            val everyDay = Schedule.Weekdays(SchedulePreset.EVERY_DAY.days)

            repo.update(id, "요가", everyDay)

            val routine = repo.observe().first().single()
            assertEquals("요가", routine.name)
            assertEquals(everyDay, routine.schedule)
            assertEquals(start, routine.createdAt)
            assertEquals(start + 5.seconds, routine.updatedAt)
        }

    @Test
    fun deleteHidesRoutineButKeepsMarkedRow() =
        runTest {
            val db = openDb(create = true)
            val repo = repo(db)
            val id = repo.create("스트레칭", mwf)
            clock.current = start + 9.seconds

            repo.delete(id)

            assertTrue(repo.observe().first().isEmpty())
            val row = db.routineQueries.selectById(id.value).executeAsOne()
            assertEquals(1L, row.deleted)
            assertEquals((start + 9.seconds).toEpochMilliseconds(), row.client_updated_at)
        }

    @Test
    fun listIsOrderedByCreatedAt() =
        runTest {
            val repo = repo(openDb(create = true))
            val first = repo.create("첫째", mwf)
            clock.current = start + 1.seconds
            val second = repo.create("둘째", mwf)
            clock.current = start + 2.seconds
            val third = repo.create("셋째", mwf)

            assertEquals(listOf(first, second, third), repo.observe().first().map { it.id })
        }

    @Test
    fun routinesSurviveReopeningTheFile() =
        runTest {
            val id = repo(openDb(create = true)).create("스트레칭", mwf)
            openDrivers.forEach { it.close() }
            openDrivers.clear()

            val routine = repo(openDb(create = false)).observe().first().single()

            assertEquals(id, routine.id)
            assertEquals("스트레칭", routine.name)
            assertEquals(mwf, routine.schedule)
        }
}
