package com.routinefit.server.sync

import org.springframework.jdbc.core.simple.JdbcClient
import java.nio.file.Files
import java.nio.file.Path
import java.time.LocalDate
import java.util.UUID

// 놓침률 테스트들이 함께 쓰는 도우미. 쿼리는 운영에서 psql로 돌리는 파일 그대로 실행한다
// (Gradle 테스트의 작업 디렉터리가 server/ 이므로 상대 경로로 읽는다)
class MissRateFixture(
    private val jdbc: JdbcClient,
) {
    // SQL이 DB의 now()를 쓰므로 기준일도 같은 식으로 DB에서 읽는다(MutableClock과 무관)
    fun today(): LocalDate =
        jdbc
            .sql("select (now() at time zone 'Etc/GMT+12')::date")
            .query(LocalDate::class.java)
            .single()

    fun clear() {
        jdbc.sql("truncate day_record, routine_schedule, routine").update()
    }

    fun insertAccount(status: String = "anonymous"): UUID {
        val id = UUID.randomUUID()
        jdbc
            .sql("insert into account (id, status, sync_version, created_at) values (:id, :status, 0, now())")
            .param("id", id)
            .param("status", status)
            .update()
        return id
    }

    fun insertRoutine(
        account: UUID,
        targetCount: Int = 1,
        deletedOn: LocalDate? = null,
    ): UUID {
        val id = UUID.randomUUID()
        jdbc
            .sql(
                """
                insert into routine (id, account_id, name, target_count, completion_method, deleted, deleted_on, version, client_updated_at, updated_at)
                values (:id, :account, '루틴', :target, 'manual', :deleted, :deletedOn, 1, now(), now())
                """.trimIndent(),
            ).param("id", id)
            .param("account", account)
            .param("target", targetCount)
            .param("deleted", deletedOn != null)
            .param("deletedOn", deletedOn)
            .update()
        return id
    }

    fun insertSchedule(
        account: UUID,
        routine: UUID,
        effectiveFrom: LocalDate,
        days: List<Int>,
    ) {
        jdbc
            .sql(
                """
                insert into routine_schedule (routine_id, effective_from, account_id, schedule, version, client_updated_at, updated_at)
                values (:routine, :from, :account, cast(:schedule as jsonb), 1, now(), now())
                """.trimIndent(),
            ).param("routine", routine)
            .param("from", effectiveFrom)
            .param("account", account)
            .param("schedule", """{"type":"weekdays","days":[${days.joinToString(",")}]}""")
            .update()
    }

    fun insertRecord(
        account: UUID,
        routine: UUID,
        date: LocalDate,
        targetCount: Int,
        count: Int,
    ) {
        jdbc
            .sql(
                """
                insert into day_record (account_id, routine_id, date, target_count, count, version, client_updated_at, updated_at)
                values (:account, :routine, :date, :target, :count, 1, now(), now())
                """.trimIndent(),
            ).param("account", account)
            .param("routine", routine)
            .param("date", date)
            .param("target", targetCount)
            .param("count", count)
            .update()
    }

    fun missRate(): List<Map<String, Any?>> = jdbc.sql(Files.readString(Path.of("metrics/miss_rate.sql"))).query().listOfRows()
}

fun Map<String, Any?>.date(): LocalDate = (this["date"] as java.sql.Date).toLocalDate()
