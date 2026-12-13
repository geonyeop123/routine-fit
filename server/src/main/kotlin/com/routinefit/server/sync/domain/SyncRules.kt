package com.routinefit.server.sync.domain

import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset

object SyncRules {
    val TARGET_COUNT = 1..20
    val COUNT = 0..20
    const val MAX_NAME_LENGTH = 200

    // 이보다 이른 날짜·시각은 받지 않는다
    val EARLIEST_DATE: LocalDate = LocalDate.of(2000, 1, 1)
    val EARLIEST: Instant = EARLIEST_DATE.atStartOfDay().toInstant(ZoneOffset.UTC)

    // push 한 번의 세 배열 합계, pull 한 페이지의 행 수 상한
    const val MAX_PUSH_ROWS = 500
    const val MAX_PULL_ROWS = 500

    // 기기 보낸 시각과 받은 시각이 이보다 더 벌어지면 기기 시계 오차로 보고 보정한다
    val CLOCK_TOLERANCE: Duration = Duration.ofMinutes(5)

    // 가장 이른 시간대. 어느 기기의 오늘도 이 오프셋의 오늘보다 늦지 않다
    private val LATEST_OFFSET: ZoneOffset = ZoneOffset.ofHours(14)

    // 요청의 모든 clientUpdatedAt에 더할 값. 오차는 재전송 사이에 거의 같아 보정된 시각이 안정된다
    fun clockCorrection(
        sentAt: Instant,
        receivedAt: Instant,
    ): Duration {
        val drift = Duration.between(sentAt, receivedAt)
        return if (drift.abs() <= CLOCK_TOLERANCE) Duration.ZERO else drift
    }

    // 보정 뒤에도 받은 시각 + 허용 오차보다 늦은 시각은 받은 시각으로 자른다(안전장치)
    fun correct(
        clientUpdatedAt: Instant,
        correction: Duration,
        receivedAt: Instant,
    ): Instant {
        val corrected = clientUpdatedAt.plus(correction)
        return if (corrected.isAfter(receivedAt.plus(CLOCK_TOLERANCE))) receivedAt else corrected
    }

    fun latestRecordDate(receivedAt: Instant): LocalDate = receivedAt.atOffset(LATEST_OFFSET).toLocalDate()
}
