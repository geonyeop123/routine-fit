package com.routinefit.server.sync.web

import com.routinefit.server.account.web.ApiResponse
import com.routinefit.server.account.web.json
import com.routinefit.server.account.web.toApiResponse
import com.routinefit.server.support.MutableClock
import org.springframework.http.HttpHeaders
import org.springframework.http.MediaType
import org.springframework.jdbc.core.simple.JdbcClient
import org.springframework.test.web.servlet.client.RestTestClient
import tools.jackson.databind.JsonNode
import tools.jackson.databind.json.JsonMapper
import tools.jackson.databind.node.NullNode
import java.time.Instant
import java.time.LocalDate
import java.time.OffsetDateTime
import java.util.UUID

// 동기화 API 테스트가 함께 쓰는 호출·조회 도우미
private val mapper = JsonMapper()

// 필드를 JSON null로 보내고 싶을 때 쓴다. Kotlin null은 필드를 뺀다
internal val JSON_NULL: NullNode = NullNode.getInstance()

// 서버가 받은 시각(MutableClock.START)과 같은 기기 보낸 시각
internal val SENT_AT: String = MutableClock.START.toString()

// 기본 수정 시각. 받은 시각보다 1시간 이르다
internal val EDITED_AT: Instant = MutableClock.START.minusSeconds(3600)

internal fun editedAt(plusSeconds: Long = 0): String = EDITED_AT.plusSeconds(plusSeconds).toString()

// 받은 시각(UTC)의 날짜. 기록·삭제 날짜의 기본값으로 쓴다
internal const val TODAY = "2023-11-14"

internal fun RestTestClient.pushRequest(
    accessToken: String?,
    body: String,
): RestTestClient.ResponseSpec =
    post()
        .uri("/sync/push")
        .contentType(MediaType.APPLICATION_JSON)
        .headers { headers -> accessToken?.let { headers.set(HttpHeaders.AUTHORIZATION, "Bearer $it") } }
        .body(body)
        .exchange()

internal fun RestTestClient.push(
    accessToken: String?,
    body: String,
): ApiResponse = pushRequest(accessToken, body).toApiResponse()

internal fun RestTestClient.pullRequest(
    accessToken: String?,
    since: Long? = null,
): RestTestClient.ResponseSpec =
    get()
        .uri(if (since == null) "/sync/pull" else "/sync/pull?since=$since")
        .headers { headers -> accessToken?.let { headers.set(HttpHeaders.AUTHORIZATION, "Bearer $it") } }
        .exchange()

internal fun RestTestClient.pull(
    accessToken: String?,
    since: Long? = null,
): ApiResponse = pullRequest(accessToken, since).toApiResponse()

// 배열 인자가 null이면 그 필드를 뺀다. 원소는 JSON 조각 문자열이다
internal fun pushJson(
    routines: List<String>? = null,
    schedules: List<String>? = null,
    records: List<String>? = null,
    sentAt: String = SENT_AT,
): String {
    val fields = mutableListOf("\"sentAt\":${quote(sentAt)}")
    routines?.let { fields += "\"routines\":${it.joinToString(",", "[", "]")}" }
    schedules?.let { fields += "\"schedules\":${it.joinToString(",", "[", "]")}" }
    records?.let { fields += "\"records\":${it.joinToString(",", "[", "]")}" }
    return fields.joinToString(",", "{", "}")
}

internal fun weekdays(vararg days: Int): Map<String, Any> = mapOf("type" to "weekdays", "days" to days.toList())

// 값은 Kotlin 값 그대로 직렬화한다. 틀린 값(문자열 숫자 등)도 그대로 넣을 수 있다. null이면 필드를 뺀다
internal fun routineJson(
    id: Any? = UUID.randomUUID().toString(),
    name: Any? = "물 마시기",
    targetCount: Any? = 1,
    shortName: Any? = null,
    originalName: Any? = null,
    originalSchedule: Any? = null,
    originalTargetCount: Any? = null,
    completionMethod: Any? = "manual",
    deleted: Any? = false,
    deletedOn: Any? = null,
    clientUpdatedAt: Any? = editedAt(),
): String =
    objectJson(
        "id" to id,
        "name" to name,
        "targetCount" to targetCount,
        "shortName" to shortName,
        "originalName" to originalName,
        "originalSchedule" to originalSchedule,
        "originalTargetCount" to originalTargetCount,
        "completionMethod" to completionMethod,
        "deleted" to deleted,
        "deletedOn" to deletedOn,
        "clientUpdatedAt" to clientUpdatedAt,
    )

internal fun scheduleJson(
    routineId: Any?,
    effectiveFrom: Any? = TODAY,
    schedule: Any? = weekdays(1, 3, 5),
    clientUpdatedAt: Any? = editedAt(),
): String =
    objectJson(
        "routineId" to routineId,
        "effectiveFrom" to effectiveFrom,
        "schedule" to schedule,
        "clientUpdatedAt" to clientUpdatedAt,
    )

internal fun recordJson(
    routineId: Any?,
    date: Any? = TODAY,
    count: Any? = 1,
    targetCount: Any? = 1,
    baseVersion: Any? = 0,
    clientUpdatedAt: Any? = editedAt(),
): String =
    objectJson(
        "routineId" to routineId,
        "date" to date,
        "count" to count,
        "targetCount" to targetCount,
        "baseVersion" to baseVersion,
        "clientUpdatedAt" to clientUpdatedAt,
    )

// push 응답 records의 한 행
internal fun pushedRecordJson(
    routineId: String,
    date: String = TODAY,
    count: Int = 1,
    targetCount: Int = 1,
    version: Long,
): String = objectJson("routineId" to routineId, "date" to date, "count" to count, "targetCount" to targetCount, "version" to version)

private fun objectJson(vararg fields: Pair<String, Any?>): String =
    mapper.writeValueAsString(fields.filter { it.second != null }.toMap(LinkedHashMap()))

internal fun syncVersion(
    jdbc: JdbcClient,
    accountId: String,
): Long =
    jdbc
        .sql("select sync_version from account where id = :id")
        .param("id", UUID.fromString(accountId))
        .query(Long::class.javaObjectType)
        .single()

internal fun countRoutines(
    jdbc: JdbcClient,
    accountId: String,
): Long =
    jdbc
        .sql("select count(*) from routine where account_id = :id")
        .param("id", UUID.fromString(accountId))
        .query(Long::class.javaObjectType)
        .single()

internal fun countSchedules(
    jdbc: JdbcClient,
    accountId: String,
): Long =
    jdbc
        .sql("select count(*) from routine_schedule where account_id = :id")
        .param("id", UUID.fromString(accountId))
        .query(Long::class.javaObjectType)
        .single()

internal data class RoutineRow(
    val accountId: UUID,
    val name: String,
    val targetCount: Int,
    val deleted: Boolean,
    val deletedOn: LocalDate?,
    val version: Long,
    val clientUpdatedAt: Instant,
    val updatedAt: Instant,
)

internal fun routineRow(
    jdbc: JdbcClient,
    id: String,
): RoutineRow? =
    jdbc
        .sql(
            "select account_id, name, target_count, deleted, deleted_on, version, client_updated_at, updated_at from routine where id = :id",
        ).param("id", UUID.fromString(id))
        .query { rs, _ ->
            RoutineRow(
                accountId = rs.getObject("account_id", UUID::class.java),
                name = rs.getString("name"),
                targetCount = rs.getInt("target_count"),
                deleted = rs.getBoolean("deleted"),
                deletedOn = rs.getObject("deleted_on", LocalDate::class.java),
                version = rs.getLong("version"),
                clientUpdatedAt = rs.getObject("client_updated_at", OffsetDateTime::class.java).toInstant(),
                updatedAt = rs.getObject("updated_at", OffsetDateTime::class.java).toInstant(),
            )
        }.optional()
        .orElse(null)

internal data class ScheduleRow(
    val accountId: UUID,
    val schedule: JsonNode,
    val version: Long,
    val clientUpdatedAt: Instant,
)

internal fun scheduleRow(
    jdbc: JdbcClient,
    routineId: String,
    effectiveFrom: String = TODAY,
): ScheduleRow? =
    jdbc
        .sql(
            "select account_id, schedule::text as schedule, version, client_updated_at from routine_schedule " +
                "where routine_id = :routineId and effective_from = :effectiveFrom",
        ).param("routineId", UUID.fromString(routineId))
        .param("effectiveFrom", LocalDate.parse(effectiveFrom))
        .query { rs, _ ->
            ScheduleRow(
                accountId = rs.getObject("account_id", UUID::class.java),
                schedule = json(rs.getString("schedule")),
                version = rs.getLong("version"),
                clientUpdatedAt = rs.getObject("client_updated_at", OffsetDateTime::class.java).toInstant(),
            )
        }.optional()
        .orElse(null)

internal fun countRecords(
    jdbc: JdbcClient,
    accountId: String,
): Long =
    jdbc
        .sql("select count(*) from day_record where account_id = :id")
        .param("id", UUID.fromString(accountId))
        .query(Long::class.javaObjectType)
        .single()

internal data class RecordRow(
    val count: Int,
    val targetCount: Int,
    val version: Long,
    val clientUpdatedAt: Instant,
)

internal fun recordRow(
    jdbc: JdbcClient,
    accountId: String,
    routineId: String,
    date: String = TODAY,
): RecordRow? =
    jdbc
        .sql(
            "select count, target_count, version, client_updated_at from day_record " +
                "where account_id = :accountId and routine_id = :routineId and date = :date",
        ).param("accountId", UUID.fromString(accountId))
        .param("routineId", UUID.fromString(routineId))
        .param("date", LocalDate.parse(date))
        .query { rs, _ ->
            RecordRow(
                count = rs.getInt("count"),
                targetCount = rs.getInt("target_count"),
                version = rs.getLong("version"),
                clientUpdatedAt = rs.getObject("client_updated_at", OffsetDateTime::class.java).toInstant(),
            )
        }.optional()
        .orElse(null)

internal fun markDeleted(
    jdbc: JdbcClient,
    accountId: String,
) {
    jdbc
        .sql("update account set status = 'deleted' where id = :id")
        .param("id", UUID.fromString(accountId))
        .update()
}

private fun quote(value: String): String = mapper.writeValueAsString(value)
