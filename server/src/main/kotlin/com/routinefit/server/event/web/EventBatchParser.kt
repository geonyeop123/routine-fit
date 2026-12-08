package com.routinefit.server.event.web

import com.routinefit.server.event.application.EventInput
import com.routinefit.server.event.domain.EventRules
import com.routinefit.server.event.domain.Platform
import org.slf4j.LoggerFactory
import tools.jackson.databind.JsonNode
import java.time.OffsetDateTime
import java.time.format.DateTimeParseException
import java.util.UUID

internal class ParsedBatch(
    val platform: Platform,
    val appVersion: String,
    val events: List<EventInput>,
    val rejected: Int,
)

// 묶음 단위 값(platform·appVersion·events 모양)은 앱 빌드마다 고정이라 틀리면 묶음 전체를 400으로 돌려보낸다.
// 이벤트 하나가 틀리면 그것만 빼고 센다. 이벤트 하나 때문에 앱 큐가 막히지 않게 한다
internal object EventBatchParser {
    private val log = LoggerFactory.getLogger(EventBatchParser::class.java)

    private val PLATFORMS = mapOf("ios" to Platform.IOS, "android" to Platform.ANDROID)

    private const val NUL = '\u0000'

    private const val LOG_LIMIT = 64

    private const val LOG_SAMPLES = 3

    fun parse(body: JsonNode): ParsedBatch {
        if (!body.isObject) throw InvalidEventBatchException()
        val events = body.get("events")
        if (events == null || !events.isArray || events.size() > EventRules.MAX_BATCH) throw InvalidEventBatchException()
        val platform = PLATFORMS[body.string("platform")] ?: throw InvalidEventBatchException()
        val appVersion = body.string("appVersion")
        if (appVersion.isNullOrEmpty() || appVersion.length > EventRules.MAX_APP_VERSION_LENGTH || NUL in appVersion) {
            throw InvalidEventBatchException()
        }

        val accepted = mutableListOf<EventInput>()
        val rejected = mutableListOf<JsonNode>()
        for (element in events) {
            val input = toInput(element)
            if (input != null) accepted.add(input) else rejected.add(element)
        }
        if (rejected.isNotEmpty()) logRejected(rejected)
        return ParsedBatch(platform, appVersion, accepted, rejected.size)
    }

    // 요청 하나에 거절이 100개까지 나올 수 있어 묶음마다 한 줄만 찍는다. 수와 앞 몇 개의 id·name이면 원인을 찾기에 충분하다.
    // props는 사용자 입력이 담길 수 있어 찍지 않는다. JSON 표기로 찍어 줄바꿈 등이 로그 줄을 깨지 않게 한다
    private fun logRejected(rejected: List<JsonNode>) {
        val samples =
            rejected.take(LOG_SAMPLES).joinToString(", ") { element ->
                "id=${forLog(element.get("id"))} name=${forLog(element.get("name"))}"
            }
        log.warn("이벤트 {}개를 거절했다. 앞 {}개: {}", rejected.size, minOf(rejected.size, LOG_SAMPLES), samples)
    }

    private fun toInput(element: JsonNode): EventInput? {
        if (!element.isObject) return null
        val id = element.string("id")?.let(::parseUuid) ?: return null
        // 이름 형식은 NUL을 포함하지 않는다
        val name = element.string("name")?.takeIf { EventRules.NAME.matches(it) } ?: return null
        val occurredAt =
            element
                .string("occurredAt")
                ?.let(::parseOffsetDateTime)
                ?.takeIf(EventRules::isWithinYears) ?: return null
        val props = element.get("props")
        val propsJson =
            when {
                props == null || props.isNull -> "{}"
                props.isObject && !containsNul(props) -> props.toString()
                else -> return null
            }
        if (propsJson.toByteArray(Charsets.UTF_8).size > EventRules.MAX_PROPS_BYTES) return null
        return EventInput(id, name, occurredAt, propsJson)
    }

    // PostgreSQL은 text·jsonb 어디에도 NUL 문자를 받지 않는다. 키와 값을 끝까지 내려가며 본다
    private fun containsNul(node: JsonNode): Boolean =
        when {
            node.isString -> NUL in node.stringValue()
            node.isObject -> node.properties().any { (key, value) -> NUL in key || containsNul(value) }
            node.isArray -> node.any(::containsNul)
            else -> false
        }

    // 길이 제한이 없는 값이 로그를 채우지 않게 JSON 표기를 앞 64자까지만 남긴다
    private fun forLog(node: JsonNode?): String? = node?.toString()?.let { if (it.length > LOG_LIMIT) it.take(LOG_LIMIT) + "…" else it }

    private fun JsonNode.string(field: String): String? = get(field)?.takeIf { it.isString }?.stringValue()

    // UUID.fromString은 "1-1-1-1-1" 같은 줄인 표기도 받으므로 표준 표기로 되돌려 같은지 본다
    private fun parseUuid(text: String): UUID? =
        try {
            UUID.fromString(text).takeIf { it.toString().equals(text, ignoreCase = true) }
        } catch (_: IllegalArgumentException) {
            null
        }

    // 오프셋이 없는 값은 기기 현지 날짜를 알 수 없어 받지 않는다
    private fun parseOffsetDateTime(text: String): OffsetDateTime? =
        try {
            OffsetDateTime.parse(text)
        } catch (_: DateTimeParseException) {
            null
        }
}

class InvalidEventBatchException : RuntimeException("묶음 단위 값이 틀린 이벤트 요청")
