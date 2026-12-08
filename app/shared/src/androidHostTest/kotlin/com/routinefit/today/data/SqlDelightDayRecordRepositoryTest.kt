package com.routinefit.today.data

import app.cash.sqldelight.db.QueryResult
import app.cash.sqldelight.driver.jdbc.sqlite.JdbcSqliteDriver
import com.routinefit.data.db.RoutineFitDatabase
import com.routinefit.routine.RoutineId
import com.routinefit.routine.Schedule
import com.routinefit.routine.TargetCount
import com.routinefit.routine.Weekday
import com.routinefit.routine.data.ScheduleCodec
import com.routinefit.routine.data.SqlDelightRoutineRepository
import com.routinefit.today.DayRecord
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.LocalDate
import java.io.File
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.time.Clock
import kotlin.time.Instant

class SqlDelightDayRecordRepositoryTest {
    private class FakeClock(
        var current: Instant,
    ) : Clock {
        override fun now(): Instant = current
    }

    private val start = Instant.fromEpochMilliseconds(1_700_000_000_000)
    private val clock = FakeClock(start)
    private lateinit var file: File
    private val openDrivers = mutableListOf<JdbcSqliteDriver>()

    private val routine = RoutineId("r1")
    private val day = LocalDate(2025, 3, 10)
    private val nextDay = LocalDate(2025, 3, 11)

    @BeforeTest
    fun setUp() {
        file = File.createTempFile("routinefit", ".db")
    }

    @AfterTest
    fun tearDown() {
        openDrivers.forEach { it.close() }
        file.delete()
    }

    private fun openDb(): RoutineFitDatabase {
        val driver = JdbcSqliteDriver("jdbc:sqlite:$file")
        openDrivers += driver
        RoutineFitDatabase.Schema.create(driver)
        return RoutineFitDatabase(driver)
    }

    private fun TestScope.repo(db: RoutineFitDatabase) = SqlDelightDayRecordRepository(db, clock, StandardTestDispatcher(testScheduler))

    @Test
    fun recordFirstCheckCreatesRowWithTargetAndClockTime() =
        runTest {
            val repo = repo(openDb())

            repo.check(routine, day, TargetCount(3))

            assertEquals(
                listOf(DayRecord(routine, day, TargetCount(3), 1, start)),
                repo.observe(day).first(),
            )
        }

    @Test
    fun recordCheckAndUndoChangeCountAndKeepZeroRow() =
        runTest {
            val repo = repo(openDb())
            val target = TargetCount(3)

            repo.check(routine, day, target)
            repo.check(routine, day, target)
            assertEquals(
                2,
                repo
                    .observe(day)
                    .first()
                    .single()
                    .doneCount,
            )

            repo.undo(routine, day, target)
            assertEquals(
                1,
                repo
                    .observe(day)
                    .first()
                    .single()
                    .doneCount,
            )

            repo.undo(routine, day, target)
            repo.undo(routine, day, target)
            val rows = repo.observe(day).first()
            assertEquals(1, rows.size)
            assertEquals(0, rows.single().doneCount)
        }

    @Test
    fun recordUndoWithoutRowWritesNothing() =
        runTest {
            val repo = repo(openDb())

            repo.undo(routine, day, TargetCount(3))

            assertTrue(repo.observe(day).first().isEmpty())
        }

    @Test
    fun recordObserveReturnsOnlyThatDate() =
        runTest {
            val repo = repo(openDb())
            repo.check(routine, day, TargetCount(3))
            repo.check(routine, nextDay, TargetCount(3))

            assertEquals(listOf(day), repo.observe(day).first().map { it.date })
        }

    private val mwf = Schedule.Weekdays(setOf(Weekday.MON, Weekday.WED, Weekday.FRI))

    // 버전 2 스키마(day_record 없음)
    private fun createVersion2Table(driver: JdbcSqliteDriver) {
        driver.execute(
            null,
            "CREATE TABLE routine (id TEXT NOT NULL PRIMARY KEY, name TEXT NOT NULL, schedule_type TEXT NOT NULL, " +
                "schedule_days TEXT NOT NULL, created_at INTEGER NOT NULL, client_updated_at INTEGER NOT NULL, " +
                "deleted INTEGER NOT NULL DEFAULT 0, target_count INTEGER NOT NULL DEFAULT 1)",
            0,
        )
    }

    private fun tableInfo(driver: JdbcSqliteDriver): List<List<String?>> =
        driver
            .executeQuery(
                null,
                "SELECT name, type, \"notnull\", dflt_value, pk FROM pragma_table_info('day_record') ORDER BY cid",
                { cursor ->
                    val rows = mutableListOf<List<String?>>()
                    while (cursor.next().value) {
                        rows += (0..4).map { cursor.getString(it) }
                    }
                    QueryResult.Value(rows)
                },
                0,
            ).value

    @Test
    fun migrationFromVersion2KeepsRoutines() =
        runTest {
            val driver = JdbcSqliteDriver("jdbc:sqlite:$file")
            openDrivers += driver
            createVersion2Table(driver)
            driver.execute(
                null,
                "INSERT INTO routine (id, name, schedule_type, schedule_days, created_at, client_updated_at, target_count) " +
                    "VALUES ('r1', '스트레칭', '${ScheduleCodec.type(mwf)}', '${ScheduleCodec.days(mwf)}', 1, 1, 4)",
                0,
            )

            RoutineFitDatabase.Schema.migrate(driver, 2, RoutineFitDatabase.Schema.version)

            val repo = SqlDelightRoutineRepository(RoutineFitDatabase(driver), clock, StandardTestDispatcher(testScheduler)) { day }
            val migrated = repo.observe().first().single()
            assertEquals("스트레칭", migrated.name)
            assertEquals(TargetCount(4), migrated.targetCount)
        }

    @Test
    fun migrationProducesSameDayRecordTableAsFreshSchema() {
        val migrated = JdbcSqliteDriver("jdbc:sqlite:$file")
        openDrivers += migrated
        createVersion2Table(migrated)
        RoutineFitDatabase.Schema.migrate(migrated, 2, RoutineFitDatabase.Schema.version)

        val fresh = JdbcSqliteDriver(JdbcSqliteDriver.IN_MEMORY)
        openDrivers += fresh
        RoutineFitDatabase.Schema.create(fresh)

        assertEquals(tableInfo(fresh), tableInfo(migrated), "마이그레이션한 표와 새로 만든 표의 열 정의가 같아야 한다")
    }
}
