package com.routinefit.server.sync.web

import com.routinefit.server.sync.application.PushInput
import com.routinefit.server.sync.application.RecordInput
import com.routinefit.server.sync.application.RejectReason
import com.routinefit.server.sync.application.Rejection
import com.routinefit.server.sync.application.RoutineInput
import com.routinefit.server.sync.application.ScheduleInput
import com.routinefit.server.sync.domain.CompletionMethod
import com.routinefit.server.sync.domain.SyncRules
import com.routinefit.server.sync.domain.WeeklySchedule
import org.slf4j.LoggerFactory
import tools.jackson.databind.JsonNode
import java.time.Instant
import java.time.LocalDate
import java.time.OffsetDateTime
import java.time.ZoneOffset
import java.time.format.DateTimeParseException
import java.util.UUID

internal class ParsedPush(
    val input: PushInput,
    val rejected: List<Rejection>,
)

// 묶음 모양(본문·sentAt·배열 자리·행 수)이 틀리면 묶음 전체를 400으로 돌려보낸다.
// 행 하나가 틀리면 그 행만 INVALID로 거절한다. 한 행 때문에 앱의 보낼 목록이 막히지 않게 한다
internal object SyncPushParser {
    private val log = LoggerFactory.getLogger(SyncPushParser::class.java)

    private const val NUL = '\u0000'

    // LocalDate.parse는 부호 붙은 다섯 자리 이상 연도도 받으므로 모양을 먼저 본다. 연도가 네 자리라 DB 범위를 넘지 않는다
    private val DATE = Regex("^\\d{4}-\\d{2}-\\d{2}$")

    private const val LATEST_YEAR = 9999

    private const val MANUAL = "manual"

    fun parse(body: JsonNode): ParsedPush {
        if (!body.isObject) throw InvalidSyncRequestException()
        val sentAt = body.string("sentAt")?.let(::parseOffsetDateTime)?.takeIf(::isInYears) ?: throw InvalidSyncRequestException()
        val routines = body.array("routines")
        val schedules = body.array("schedules")
        val records = body.array("records")
        if (routines.size + schedules.size + records.size > SyncRules.MAX_PUSH_ROWS) throw InvalidSyncRequestException()

        val rejected = mutableListOf<Rejection>()
        val routineInputs = mutableListOf<RoutineInput>()
        for (element in routines) {
            val input = toRoutine(element)
            if (input != null) routineInputs += input else rejected += Rejection.routine(element.string("id"), RejectReason.INVALID)
        }
        val scheduleInputs = mutableListOf<ScheduleInput>()
        for (element in schedules) {
            val input = toSchedule(element)
            if (input != null) {
                scheduleInputs += input
            } else {
                rejected += Rejection.schedule(element.string("routineId"), element.string("effectiveFrom"), RejectReason.INVALID)
            }
        }
        val recordInputs = mutableListOf<RecordInput>()
        for (element in records) {
            val input = toRecord(element)
            if (input != null) {
                recordInputs += input
            } else {
                rejected += Rejection.record(element.string("routineId"), element.string("date"), RejectReason.INVALID)
            }
        }
        if (rejected.isNotEmpty()) logRejected(rejected)
        return ParsedPush(PushInput(sentAt.toInstant(), routineInputs, scheduleInputs, recordInputs), rejected)
    }

    // 요청 하나에 거절이 500개까지 나올 수 있어 묶음마다 한 줄만 찍는다. 이름 등 사용자 입력은 찍지 않는다
    private fun logRejected(rejected: List<Rejection>) {
        val counts = rejected.groupingBy { it.type }.eachCount()
        log.warn("동기화 행 {}개를 형식 오류로 거절했다: {}", rejected.size, counts)
    }

    private fun toRoutine(element: JsonNode): RoutineInput? {
        if (!element.isObject) return null
        val id = element.string("id")?.let(::parseUuid) ?: return null
        val name = element.string("name")?.takeIf(::isValidName) ?: return null
        val targetCount = element.int("targetCount")?.takeIf { it in SyncRules.TARGET_COUNT } ?: return null
        val shortName = element.optional("shortName") { it.stringOrNull()?.takeIf(::isValidName) } ?: return null
        val originalName = element.optional("originalName") { it.stringOrNull()?.takeIf(::isValidName) } ?: return null
        val originalSchedule = element.optional("originalSchedule", ::parseSchedule) ?: return null
        val originalTargetCount =
            element.optional("originalTargetCount") { it.intOrNull()?.takeIf { n -> n in SyncRules.TARGET_COUNT } } ?: return null
        if (element.string("completionMethod") != MANUAL) return null
        val deleted = element.get("deleted")?.takeIf { it.isBoolean }?.booleanValue() ?: return null
        val deletedOn = element.optional("deletedOn") { it.stringOrNull()?.let(::parseDate) } ?: return null
        if (deleted != (deletedOn.value != null)) return null
        val clientUpdatedAt = element.clientUpdatedAt() ?: return null
        return RoutineInput(
            id = id,
            name = name,
            targetCount = targetCount,
            shortName = shortName.value,
            originalName = originalName.value,
            originalSchedule = originalSchedule.value,
            originalTargetCount = originalTargetCount.value,
            completionMethod = CompletionMethod.MANUAL,
            deletedOn = deletedOn.value,
            clientUpdatedAt = clientUpdatedAt,
        )
    }

    private fun toSchedule(element: JsonNode): ScheduleInput? {
        if (!element.isObject) return null
        val routineId = element.string("routineId")?.let(::parseUuid) ?: return null
        val effectiveFrom = element.string("effectiveFrom")?.let(::parseDate) ?: return null
        val schedule = element.get("schedule")?.let(::parseSchedule) ?: return null
        val clientUpdatedAt = element.clientUpdatedAt() ?: return null
        return ScheduleInput(routineId, effectiveFrom, schedule, clientUpdatedAt)
    }

    // 날짜의 위쪽 한계(받은 시각의 UTC+14 날짜)는 받은 시각을 아는 서비스가 본다
    private fun toRecord(element: JsonNode): RecordInput? {
        if (!element.isObject) return null
        val routineId = element.string("routineId")?.let(::parseUuid) ?: return null
        val date = element.string("date")?.let(::parseDate) ?: return null
        val count = element.int("count")?.takeIf { it in SyncRules.COUNT } ?: return null
        val targetCount = element.int("targetCount")?.takeIf { it in SyncRules.TARGET_COUNT } ?: return null
        val baseVersion = element.get("baseVersion")?.longOrNull()?.takeIf { it >= 0 } ?: return null
        val clientUpdatedAt = element.clientUpdatedAt() ?: return null
        return RecordInput(routineId, date, count, targetCount, baseVersion, clientUpdatedAt)
    }

    // {"type":"weekdays","days":[1..7]}. WeeklySchedule은 집합이라 겹친 요일을 조용히 합치므로 여기서 거절한다
    private fun parseSchedule(node: JsonNode): WeeklySchedule? {
        if (!node.isObject || node.string("type") != ScheduleJson.WEEKDAYS) return null
        val days = node.get("days")?.takeIf { it.isArray && !it.isEmpty } ?: return null
        val parsed = mutableSetOf<Int>()
        for (day in days) {
            val value = day.intOrNull()?.takeIf { it in 1..7 } ?: return null
            if (!parsed.add(value)) return null
        }
        return WeeklySchedule(parsed)
    }

    // 1..200자(코드 포인트), 공백만은 안 되고 NUL은 PostgreSQL text가 받지 않는다. 앞뒤 공백은 그대로 둔다
    private fun isValidName(name: String): Boolean =
        !name.isBlank() && name.codePointCount(0, name.length) <= SyncRules.MAX_NAME_LENGTH && NUL !in name

    private fun JsonNode.clientUpdatedAt(): Instant? =
        string("clientUpdatedAt")
            ?.let(::parseOffsetDateTime)
            ?.takeIf(::isInYears)
            ?.toInstant()

    // 보정 값(받은 시각 - sentAt)을 행 시각에 더하므로, sentAt이나 행 시각이 터무니없으면 보정한 시각이 Instant·DB 범위를 넘는다.
    // 둘 다 2000..9999년(UTC)이면 보정한 값이 Instant 안에 머문다
    private fun isInYears(at: OffsetDateTime): Boolean {
        val instant = at.toInstant()
        return !instant.isBefore(SyncRules.EARLIEST) && instant.atOffset(ZoneOffset.UTC).year <= LATEST_YEAR
    }

    private fun parseDate(text: String): LocalDate? {
        if (!DATE.matches(text)) return null
        return try {
            LocalDate.parse(text).takeIf { !it.isBefore(SyncRules.EARLIEST_DATE) }
        } catch (_: DateTimeParseException) {
            null
        }
    }

    // 배열 자리. 없거나 null이면 빈 배열, 다른 값이면 묶음 400
    private fun JsonNode.array(field: String): List<JsonNode> {
        val node = get(field)
        return when {
            node == null || node.isNull -> emptyList()
            node.isArray -> node.toList()
            else -> throw InvalidSyncRequestException()
        }
    }

    // 생략 가능한 필드. 없거나 null이면 Field(null), 있는데 틀리면 null(그 행 거절)
    private fun <T : Any> JsonNode.optional(
        field: String,
        parse: (JsonNode) -> T?,
    ): Field<T>? {
        val node = get(field)
        if (node == null || node.isNull) return Field(null)
        return parse(node)?.let { Field(it) }
    }

    private class Field<T : Any>(
        val value: T?,
    )

    private fun JsonNode.string(field: String): String? = get(field)?.stringOrNull()

    private fun JsonNode.stringOrNull(): String? = takeIf { it.isString }?.stringValue()

    private fun JsonNode.int(field: String): Int? = get(field)?.intOrNull()

    // 1.0이나 "1"은 받지 않는다. 정수 표기만 받는다
    private fun JsonNode.intOrNull(): Int? = takeIf { it.isIntegralNumber && it.canConvertToInt() }?.intValue()

    private fun JsonNode.longOrNull(): Long? = takeIf { it.isIntegralNumber && it.canConvertToLong() }?.longValue()

    // UUID.fromString은 "1-1-1-1-1" 같은 줄인 표기도 받으므로 표준 표기로 되돌려 같은지 본다
    private fun parseUuid(text: String): UUID? =
        try {
            UUID.fromString(text).takeIf { it.toString().equals(text, ignoreCase = true) }
        } catch (_: IllegalArgumentException) {
            null
        }

    // 오프셋이 없는 값은 어느 시각인지 알 수 없어 받지 않는다
    private fun parseOffsetDateTime(text: String): OffsetDateTime? =
        try {
            OffsetDateTime.parse(text)
        } catch (_: DateTimeParseException) {
            null
        }
}

class InvalidSyncRequestException : RuntimeException("묶음 모양이 틀린 동기화 요청")
