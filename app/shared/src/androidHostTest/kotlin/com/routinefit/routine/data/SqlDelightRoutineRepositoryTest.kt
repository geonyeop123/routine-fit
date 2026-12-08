package com.routinefit.routine.data

import app.cash.sqldelight.db.QueryResult
import app.cash.sqldelight.driver.jdbc.sqlite.JdbcSqliteDriver
import com.routinefit.data.db.RoutineFitDatabase
import com.routinefit.routine.Schedule
import com.routinefit.routine.SchedulePreset
import com.routinefit.routine.TargetCount
import com.routinefit.routine.Weekday
import com.routinefit.today.data.SqlDelightDayRecordRepository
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

    private val today = LocalDate(2025, 3, 11)
    private val yesterday = LocalDate(2025, 3, 10)

    private fun TestScope.repo(db: RoutineFitDatabase) =
        SqlDelightRoutineRepository(db, clock, StandardTestDispatcher(testScheduler)) { today }

    private val mwf = Schedule.Weekdays(setOf(Weekday.MON, Weekday.WED, Weekday.FRI))

    @Test
    fun createShowsRoutineWithUuidV7AndClockTimes() =
        runTest {
            val repo = repo(openDb(create = true))
            val id = repo.create("스트레칭", mwf, TargetCount.DEFAULT)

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
            val id = repo.create("스트레칭", mwf, TargetCount.DEFAULT)
            clock.current = start + 5.seconds
            val everyDay = Schedule.Weekdays(SchedulePreset.EVERY_DAY.days)

            repo.update(id, "요가", everyDay, TargetCount.DEFAULT)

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
            val id = repo.create("스트레칭", mwf, TargetCount.DEFAULT)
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
            val first = repo.create("첫째", mwf, TargetCount.DEFAULT)
            clock.current = start + 1.seconds
            val second = repo.create("둘째", mwf, TargetCount.DEFAULT)
            clock.current = start + 2.seconds
            val third = repo.create("셋째", mwf, TargetCount.DEFAULT)

            assertEquals(listOf(first, second, third), repo.observe().first().map { it.id })
        }

    @Test
    fun routinesSurviveReopeningTheFile() =
        runTest {
            val id = repo(openDb(create = true)).create("스트레칭", mwf, TargetCount.DEFAULT)
            openDrivers.forEach { it.close() }
            openDrivers.clear()

            val routine = repo(openDb(create = false)).observe().first().single()

            assertEquals(id, routine.id)
            assertEquals("스트레칭", routine.name)
            assertEquals(mwf, routine.schedule)
        }

    @Test
    fun targetCountIsStoredAndUpdated() =
        runTest {
            val repo = repo(openDb(create = true))
            val id = repo.create("스트레칭", mwf, TargetCount(3))
            assertEquals(
                TargetCount(3),
                repo
                    .observe()
                    .first()
                    .single()
                    .targetCount,
            )

            repo.update(id, "스트레칭", mwf, TargetCount(7))

            assertEquals(
                TargetCount(7),
                repo
                    .observe()
                    .first()
                    .single()
                    .targetCount,
            )
        }

    @Test
    fun updateTargetSyncsTodayRecordOnly() =
        runTest {
            val db = openDb(create = true)
            val repo = repo(db)
            val records = SqlDelightDayRecordRepository(db, clock, StandardTestDispatcher(testScheduler))
            val id = repo.create("스트레칭", mwf, TargetCount(3))
            records.check(id, yesterday, TargetCount(3))
            records.check(id, today, TargetCount(3))

            repo.update(id, "스트레칭", mwf, TargetCount(2))

            assertEquals(
                2,
                records
                    .observe(today)
                    .first()
                    .single()
                    .targetCount.value,
            )
            assertEquals(
                3,
                records
                    .observe(yesterday)
                    .first()
                    .single()
                    .targetCount.value,
            )
        }

    @Test
    fun updateWithSameTargetKeepsTodayRecordUntouched() =
        runTest {
            val db = openDb(create = true)
            val repo = repo(db)
            val records = SqlDelightDayRecordRepository(db, clock, StandardTestDispatcher(testScheduler))
            val id = repo.create("스트레칭", mwf, TargetCount(3))
            records.check(id, today, TargetCount(3))
            val t0 = clock.current

            clock.current = start + 7.seconds
            repo.update(id, "새 이름", mwf, TargetCount(3))

            assertEquals(
                t0,
                records
                    .observe(today)
                    .first()
                    .single()
                    .updatedAt,
            )
        }

    // 버전 1 스키마(target_count 없음)
    private fun createVersion1Table(driver: JdbcSqliteDriver) {
        driver.execute(
            null,
            "CREATE TABLE routine (id TEXT NOT NULL PRIMARY KEY, name TEXT NOT NULL, schedule_type TEXT NOT NULL, " +
                "schedule_days TEXT NOT NULL, created_at INTEGER NOT NULL, client_updated_at INTEGER NOT NULL, " +
                "deleted INTEGER NOT NULL DEFAULT 0)",
            0,
        )
    }

    private fun tableInfo(driver: JdbcSqliteDriver): List<List<String?>> =
        driver
            .executeQuery(
                null,
                "SELECT name, type, \"notnull\", dflt_value, pk FROM pragma_table_info('routine') ORDER BY cid",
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
    fun migrationFromVersion1KeepsRoutinesWithTargetCountOne() =
        runTest {
            val driver = JdbcSqliteDriver("jdbc:sqlite:$file")
            openDrivers += driver
            createVersion1Table(driver)
            driver.execute(
                null,
                "INSERT INTO routine (id, name, schedule_type, schedule_days, created_at, client_updated_at) " +
                    "VALUES ('r1', '스트레칭', '${ScheduleCodec.type(mwf)}', '${ScheduleCodec.days(mwf)}', 1, 1)",
                0,
            )

            RoutineFitDatabase.Schema.migrate(driver, 1, RoutineFitDatabase.Schema.version)

            val routine = repo(RoutineFitDatabase(driver)).observe().first().single()
            assertEquals("스트레칭", routine.name)
            assertEquals(mwf, routine.schedule)
            assertEquals(TargetCount(1), routine.targetCount)
        }

    @Test
    fun migrationProducesSameTableAsFreshSchema() {
        val migrated = JdbcSqliteDriver("jdbc:sqlite:$file")
        openDrivers += migrated
        createVersion1Table(migrated)
        RoutineFitDatabase.Schema.migrate(migrated, 1, RoutineFitDatabase.Schema.version)

        val fresh = JdbcSqliteDriver(JdbcSqliteDriver.IN_MEMORY)
        openDrivers += fresh
        RoutineFitDatabase.Schema.create(fresh)

        assertEquals(tableInfo(fresh), tableInfo(migrated), "마이그레이션한 표와 새로 만든 표의 열 정의가 같아야 한다")
    }
}
