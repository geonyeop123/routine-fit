package com.routinefit.server.event.domain

import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.OffsetDateTime

object EventRules {
    // 이벤트 이름은 목록이 아니라 형식만 본다. 앱이 새 이벤트를 먼저 보내도 서버 배포 없이 쌓인다
    val NAME = Regex("^[a-z][a-z0-9_]{0,63}$")

    // props를 직렬화한 UTF-8 바이트 수의 상한
    const val MAX_PROPS_BYTES = 4096
    const val MAX_BATCH = 100
    const val MAX_APP_VERSION_LENGTH = 32

    // 기기 시계가 이보다 더 빠르면 받은 시각으로 바꾼다. 빠른 시계가 미래 코호트·활동일을 만들지 않게 한다
    val FUTURE_TOLERANCE: Duration = Duration.ofMinutes(5)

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
