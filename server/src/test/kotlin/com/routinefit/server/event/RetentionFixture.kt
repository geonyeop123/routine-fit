package com.routinefit.server.event

import org.springframework.jdbc.core.simple.JdbcClient
import java.nio.file.Files
import java.nio.file.Path
import java.time.LocalDate
import java.time.OffsetDateTime
import java.time.ZoneOffset
import java.util.UUID

// 리텐션 테스트들이 함께 쓰는 도우미. 쿼리는 운영에서 psql로 돌리는 파일 그대로 실행한다
// (Gradle 테스트의 작업 디렉터리가 server/ 이므로 상대 경로로 읽는다)
class RetentionFixture(
    private val jdbc: JdbcClient,
) {
    // SQL이 DB의 now()를 쓰므로 기준일도 같은 식으로 DB에서 읽는다(MutableClock과 무관)
    fun today(): LocalDate =
        jdbc
            .sql("select (now() at time zone 'Etc/GMT+12')::date")
            .query(LocalDate::class.java)
            .single()

    fun insertEvent(
        account: UUID,
        name: String,
        localDate: LocalDate,
        occurredAt: OffsetDateTime = localDate.atTime(12, 0).atOffset(ZoneOffset.UTC),
    ) {
        jdbc
            .sql(
                """
                insert into event (id, account_id, name, props, occurred_at, local_date, received_at, platform, app_version)
                values (:id, :account, :name, '{}'::jsonb, :occurredAt, :localDate, :occurredAt, 'ios', '1.0.0')
                """.trimIndent(),
            ).param("id", UUID.randomUUID())
            .param("account", account)
            .param("name", name)
            .param("occurredAt", occurredAt)
            .param("localDate", localDate)
            .update()
    }

    fun retention(): List<Map<String, Any?>> = jdbc.sql(Files.readString(Path.of("metrics/retention.sql"))).query().listOfRows()
}

fun Map<String, Any?>.cohortDate(): LocalDate = (this["cohort_date"] as java.sql.Date).toLocalDate()
