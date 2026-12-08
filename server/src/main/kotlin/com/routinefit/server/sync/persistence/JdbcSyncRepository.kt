package com.routinefit.server.sync.persistence

import com.routinefit.server.sync.domain.CompletionMethod
import com.routinefit.server.sync.domain.DayRecord
import com.routinefit.server.sync.domain.RoutineSchedule
import com.routinefit.server.sync.domain.SyncRepository
import com.routinefit.server.sync.domain.SyncedRoutine
import com.routinefit.server.sync.domain.WeeklySchedule
import org.springframework.jdbc.core.RowMapper
import org.springframework.jdbc.core.simple.JdbcClient
import org.springframework.stereotype.Repository
import tools.jackson.databind.json.JsonMapper
import java.sql.ResultSet
import java.sql.Types
import java.time.Instant
import java.time.LocalDate
import java.time.OffsetDateTime
import java.time.ZoneOffset
import java.util.UUID

// 잠금은 호출자 몫이다. 같은 계정의 push는 계정 행 FOR UPDATE로 이미 한 줄로 서 있다
@Repository
class JdbcSyncRepository(
    private val jdbc: JdbcClient,
) : SyncRepository {
    override fun findRoutine(id: UUID): SyncedRoutine? =
        jdbc
            .sql("select $ROUTINE_COLUMNS from routine where id = :id")
            .param("id", id)
            .query(ROUTINE_MAPPER)
            .optional()
            .orElse(null)

    // 계정은 바꾸지 않는다. 서비스가 미리 확인해도 두 계정이 같은 새 id를 동시에 넣으면 둘 다 "없음"을 보므로,
    // 같은 계정의 행일 때만 덮어쓴다. 다른 계정의 행이면 쓰지 않고 false를 준다
    override fun upsertRoutine(
        routine: SyncedRoutine,
        updatedAt: Instant,
    ): Boolean =
        jdbc
            .sql(
                """
                insert into routine (id, account_id, name, target_count, short_name, original_name, original_schedule,
                    original_target_count, completion_method, deleted, deleted_on, version, client_updated_at, updated_at)
                values (:id, :accountId, :name, :targetCount, :shortName, :originalName, cast(:originalSchedule as jsonb),
                    :originalTargetCount, :completionMethod, :deleted, :deletedOn, :version, :clientUpdatedAt, :updatedAt)
                on conflict (id) do update set
                    name = excluded.name,
                    target_count = excluded.target_count,
                    short_name = excluded.short_name,
                    original_name = excluded.original_name,
                    original_schedule = excluded.original_schedule,
                    original_target_count = excluded.original_target_count,
                    completion_method = excluded.completion_method,
                    deleted = excluded.deleted,
                    deleted_on = excluded.deleted_on,
                    version = excluded.version,
                    client_updated_at = excluded.client_updated_at,
                    updated_at = excluded.updated_at
                where routine.account_id = excluded.account_id
                """.trimIndent(),
            ).param("id", routine.id)
            .param("accountId", routine.accountId)
            .param("name", routine.name)
            .param("targetCount", routine.targetCount)
            .param("shortName", routine.shortName, Types.VARCHAR)
            .param("originalName", routine.originalName, Types.VARCHAR)
            .param("originalSchedule", routine.originalSchedule?.let(ScheduleCodec::write), Types.VARCHAR)
            .param("originalTargetCount", routine.originalTargetCount, Types.INTEGER)
            .param("completionMethod", routine.completionMethod.name.lowercase())
            .param("deleted", routine.deletedOn != null)
            .param("deletedOn", routine.deletedOn, Types.DATE)
            .param("version", routine.version)
            .param("clientUpdatedAt", routine.clientUpdatedAt.toColumn())
            .param("updatedAt", updatedAt.toColumn())
            .update() == 1

    override fun findSchedule(
        routineId: UUID,
        effectiveFrom: LocalDate,
    ): RoutineSchedule? =
        jdbc
            .sql("select $SCHEDULE_COLUMNS from routine_schedule where routine_id = :routineId and effective_from = :effectiveFrom")
            .param("routineId", routineId)
            .param("effectiveFrom", effectiveFrom)
            .query(SCHEDULE_MAPPER)
            .optional()
            .orElse(null)

    override fun upsertSchedule(
        schedule: RoutineSchedule,
        updatedAt: Instant,
    ) {
        jdbc
            .sql(
                """
                insert into routine_schedule (routine_id, effective_from, account_id, schedule, version, client_updated_at, updated_at)
                values (:routineId, :effectiveFrom, :accountId, cast(:schedule as jsonb), :version, :clientUpdatedAt, :updatedAt)
                on conflict (routine_id, effective_from) do update set
                    schedule = excluded.schedule,
                    version = excluded.version,
                    client_updated_at = excluded.client_updated_at,
                    updated_at = excluded.updated_at
                """.trimIndent(),
            ).param("routineId", schedule.routineId)
            .param("effectiveFrom", schedule.effectiveFrom)
            .param("accountId", schedule.accountId)
            .param("schedule", ScheduleCodec.write(schedule.schedule))
            .param("version", schedule.version)
            .param("clientUpdatedAt", schedule.clientUpdatedAt.toColumn())
            .param("updatedAt", updatedAt.toColumn())
            .update()
    }

    override fun findRecord(
        accountId: UUID,
        routineId: UUID,
        date: LocalDate,
    ): DayRecord? =
        jdbc
            .sql("select $RECORD_COLUMNS from day_record where account_id = :accountId and routine_id = :routineId and date = :date")
            .param("accountId", accountId)
            .param("routineId", routineId)
            .param("date", date)
            .query(RECORD_MAPPER)
            .optional()
            .orElse(null)

    override fun upsertRecord(
        record: DayRecord,
        updatedAt: Instant,
    ) {
        jdbc
            .sql(
                """
                insert into day_record (account_id, routine_id, date, target_count, count, version, client_updated_at, updated_at)
                values (:accountId, :routineId, :date, :targetCount, :count, :version, :clientUpdatedAt, :updatedAt)
                on conflict (account_id, routine_id, date) do update set
                    target_count = excluded.target_count,
                    count = excluded.count,
                    version = excluded.version,
                    client_updated_at = excluded.client_updated_at,
                    updated_at = excluded.updated_at
                """.trimIndent(),
            ).param("accountId", record.accountId)
            .param("routineId", record.routineId)
            .param("date", record.date)
            .param("targetCount", record.targetCount)
            .param("count", record.count)
            .param("version", record.version)
            .param("clientUpdatedAt", record.clientUpdatedAt.toColumn())
            .param("updatedAt", updatedAt.toColumn())
            .update()
    }

    override fun routinesAfter(
        accountId: UUID,
        since: Long,
        limit: Int,
    ): List<SyncedRoutine> = after("routine", ROUTINE_COLUMNS, ROUTINE_MAPPER, accountId, since, limit)

    override fun schedulesAfter(
        accountId: UUID,
        since: Long,
        limit: Int,
    ): List<RoutineSchedule> = after("routine_schedule", SCHEDULE_COLUMNS, SCHEDULE_MAPPER, accountId, since, limit)

    override fun recordsAfter(
        accountId: UUID,
        since: Long,
        limit: Int,
    ): List<DayRecord> = after("day_record", RECORD_COLUMNS, RECORD_MAPPER, accountId, since, limit)

    // (account_id, version) 인덱스로 커서 뒤를 읽는다
    private fun <T : Any> after(
        table: String,
        columns: String,
        mapper: RowMapper<T>,
        accountId: UUID,
        since: Long,
        limit: Int,
    ): List<T> =
        jdbc
            .sql("select $columns from $table where account_id = :accountId and version > :since order by version limit :limit")
            .param("accountId", accountId)
            .param("since", since)
            .param("limit", limit)
            .query(mapper)
            .list()

    private companion object {
        const val ROUTINE_COLUMNS =
            "id, account_id, name, target_count, short_name, original_name, original_schedule::text as original_schedule, " +
                "original_target_count, completion_method, deleted_on, version, client_updated_at"
        const val SCHEDULE_COLUMNS = "routine_id, effective_from, account_id, schedule::text as schedule, version, client_updated_at"
        const val RECORD_COLUMNS = "account_id, routine_id, date, target_count, count, version, client_updated_at"

        val ROUTINE_MAPPER =
            RowMapper { rs, _ ->
                SyncedRoutine(
                    id = rs.getObject("id", UUID::class.java),
                    accountId = rs.getObject("account_id", UUID::class.java),
                    name = rs.getString("name"),
                    targetCount = rs.getInt("target_count"),
                    shortName = rs.getString("short_name"),
                    originalName = rs.getString("original_name"),
                    originalSchedule = rs.getString("original_schedule")?.let(ScheduleCodec::read),
                    originalTargetCount = rs.getInt("original_target_count").takeUnless { rs.wasNull() },
                    completionMethod = CompletionMethod.valueOf(rs.getString("completion_method").uppercase()),
                    deletedOn = rs.getObject("deleted_on", LocalDate::class.java),
                    clientUpdatedAt = rs.getInstant("client_updated_at"),
                    version = rs.getLong("version"),
                )
            }

        val SCHEDULE_MAPPER =
            RowMapper { rs, _ ->
                RoutineSchedule(
                    routineId = rs.getObject("routine_id", UUID::class.java),
                    accountId = rs.getObject("account_id", UUID::class.java),
                    effectiveFrom = rs.getObject("effective_from", LocalDate::class.java),
                    schedule = ScheduleCodec.read(rs.getString("schedule")),
                    clientUpdatedAt = rs.getInstant("client_updated_at"),
                    version = rs.getLong("version"),
                )
            }

        val RECORD_MAPPER =
            RowMapper { rs, _ ->
                DayRecord(
                    accountId = rs.getObject("account_id", UUID::class.java),
                    routineId = rs.getObject("routine_id", UUID::class.java),
                    date = rs.getObject("date", LocalDate::class.java),
                    targetCount = rs.getInt("target_count"),
                    count = rs.getInt("count"),
                    clientUpdatedAt = rs.getInstant("client_updated_at"),
                    version = rs.getLong("version"),
                )
            }

        // PostgreSQL 드라이버는 timestamptz를 OffsetDateTime으로 주고받는다
        fun Instant.toColumn(): OffsetDateTime = OffsetDateTime.ofInstant(this, ZoneOffset.UTC)

        fun ResultSet.getInstant(column: String): Instant = getObject(column, OffsetDateTime::class.java).toInstant()
    }
}

// 주기 jsonb: {"type":"weekdays","days":[오름차순 ISO 요일 번호]}. 앱 ScheduleCodec과 같은 모양이다
private object ScheduleCodec {
    private const val WEEKDAYS = "weekdays"

    private val mapper = JsonMapper()

    fun write(schedule: WeeklySchedule): String = mapper.writeValueAsString(mapOf("type" to WEEKDAYS, "days" to schedule.days.sorted()))

    fun read(json: String): WeeklySchedule {
        val node = mapper.readTree(json)
        check(node.get("type")?.stringValue() == WEEKDAYS) { "모르는 주기 형식" }
        return WeeklySchedule(
            node
                .get("days")
                .values()
                .map { it.intValue() }
                .toSet(),
        )
    }
}
