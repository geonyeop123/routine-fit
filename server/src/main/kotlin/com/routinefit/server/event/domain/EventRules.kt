package com.routinefit.server.event.domain

import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.OffsetDateTime
import java.time.ZoneOffset

object EventRules {
    // 이벤트 이름은 목록이 아니라 형식만 본다. 앱이 새 이벤트를 먼저 보내도 서버 배포 없이 쌓인다
    val NAME = Regex("^[a-z][a-z0-9_]{0,63}$")

    // props를 직렬화한 UTF-8 바이트 수의 상한
    const val MAX_PROPS_BYTES = 4096
    const val MAX_BATCH = 100
    const val MAX_APP_VERSION_LENGTH = 32

    // 기기 시계가 이보다 더 빠르면 받은 시각으로 바꾼다. 빠른 시계가 미래 코호트·활동일을 만들지 않게 한다
    val FUTURE_TOLERANCE: Duration = Duration.ofMinutes(5)

    // 받는 시각의 연도(UTC, 미래 보정 뒤). 범위 밖은 이벤트 하나만 거절해 DB가 못 받는 값이 묶음 전체를 500으로 만들지 않게 한다
    val YEARS = 2000..9999
    private val EARLIEST: Instant = LocalDate.of(YEARS.first, 1, 1).atStartOfDay().toInstant(ZoneOffset.UTC)

    // 미래로 넘친 값은 occurrence가 받은 시각(범위 안)으로 바꾸므로, 보정 전 값으로는 아래쪽 경계만 보면 된다
    fun isWithinYears(occurredAt: OffsetDateTime): Boolean = !occurredAt.toInstant().isBefore(EARLIEST)

    // 기록할 시각과 기기 현지 날짜. 날짜는 쓴 시각을 앱이 보낸 오프셋으로 날짜화한다
    fun occurrence(
        occurredAt: OffsetDateTime,
        receivedAt: Instant,
    ): Occurrence {
        val reported = occurredAt.toInstant()
        val at = if (reported.isAfter(receivedAt.plus(FUTURE_TOLERANCE))) receivedAt else reported
        return Occurrence(at, at.atOffset(occurredAt.offset).toLocalDate())
    }
}

data class Occurrence(
    val at: Instant,
    val localDate: LocalDate,
)
