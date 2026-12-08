package com.routinefit.server.event.web

import com.routinefit.server.account.web.ApiResponse
import com.routinefit.server.account.web.json
import com.routinefit.server.account.web.toApiResponse
import org.springframework.http.HttpHeaders
import org.springframework.http.MediaType
import org.springframework.jdbc.core.RowMapper
import org.springframework.jdbc.core.simple.JdbcClient
import org.springframework.test.web.servlet.client.RestTestClient
import tools.jackson.databind.JsonNode
import tools.jackson.databind.json.JsonMapper
import java.time.Instant
import java.time.LocalDate
import java.time.OffsetDateTime
import java.util.UUID

// 이벤트 API 테스트가 함께 쓰는 호출·조회 도우미
private val mapper = JsonMapper()

// MutableClock.START(2023-11-14T22:13:20Z)를 +09:00으로 적은 값이다
internal const val OCCURRED_AT = "2023-11-15T07:13:20+09:00"

internal fun RestTestClient.eventsRequest(
    accessToken: String?,
    body: String,
): RestTestClient.ResponseSpec =
    post()
        .uri("/events")
        .contentType(MediaType.APPLICATION_JSON)
        .headers { headers -> accessToken?.let { headers.set(HttpHeaders.AUTHORIZATION, "Bearer $it") } }
        .body(body)
        .exchange()

internal fun RestTestClient.postEvents(
    accessToken: String?,
    body: String,
): ApiResponse = eventsRequest(accessToken, body).toApiResponse()

// props가 null이면 필드를 빼고, 문자열이면 JSON 조각으로 그대로 넣는다
internal fun eventJson(
    id: String = UUID.randomUUID().toString(),
    name: String = "app_active",
    occurredAt: String = OCCURRED_AT,
    props: String? = "{}",
): String {
    val fields = mutableListOf("\"id\":${quote(id)}", "\"name\":${quote(name)}", "\"occurredAt\":${quote(occurredAt)}")
    props?.let { fields += "\"props\":$it" }
    return fields.joinToString(",", "{", "}")
}

internal fun batchJson(
    events: List<String>,
    platform: String = "ios",
    appVersion: String = "1.0.0",
): String = """{"platform":${quote(platform)},"appVersion":${quote(appVersion)},"events":[${events.joinToString(",")}]}"""

internal fun countEvents(
    jdbc: JdbcClient,
    accountId: String,
): Long =
    jdbc
        .sql("select count(*) from event where account_id = :id")
        .param("id", UUID.fromString(accountId))
        .query(Long::class.javaObjectType)
        .single()

internal data class EventRow(
    val id: UUID,
    val accountId: UUID,
    val name: String,
    val props: JsonNode,
    val occurredAt: Instant,
    val localDate: LocalDate,
    val receivedAt: Instant,
    val platform: String,
    val appVersion: String,
)

internal fun eventRows(
    jdbc: JdbcClient,
    accountId: String,
): List<EventRow> =
    jdbc
        .sql(
            "select id, account_id, name, props::text as props, occurred_at, local_date, received_at, platform, app_version " +
                "from event where account_id = :id order by occurred_at, id",
        ).param("id", UUID.fromString(accountId))
        .query(
            RowMapper { rs, _ ->
                EventRow(
                    id = rs.getObject("id", UUID::class.java),
                    accountId = rs.getObject("account_id", UUID::class.java),
                    name = rs.getString("name"),
                    props = json(rs.getString("props")),
                    occurredAt = rs.getObject("occurred_at", OffsetDateTime::class.java).toInstant(),
                    localDate = rs.getObject("local_date", LocalDate::class.java),
                    receivedAt = rs.getObject("received_at", OffsetDateTime::class.java).toInstant(),
                    platform = rs.getString("platform"),
                    appVersion = rs.getString("app_version"),
                )
            },
        ).list()

private fun quote(value: String): String = mapper.writeValueAsString(value)
