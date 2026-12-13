package com.routinefit.server.sync.domain

import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test
import java.time.Duration
import java.time.Instant
import java.time.LocalDate

class SyncRulesTest {
    private val receivedAt = Instant.parse("2026-01-01T12:00:00Z")

    @Test
    fun `5분 이내 차이는 보정하지 않는다`() {
        assertThat(SyncRules.clockCorrection(receivedAt.plus(Duration.ofMinutes(5)), receivedAt)).isEqualTo(Duration.ZERO)
        assertThat(SyncRules.clockCorrection(receivedAt.minus(Duration.ofMinutes(5)), receivedAt)).isEqualTo(Duration.ZERO)
    }

    @Test
    fun `10분 빠른 기기의 시각은 10분 당긴다`() {
        val sentAt = receivedAt.plus(Duration.ofMinutes(10))
        val correction = SyncRules.clockCorrection(sentAt, receivedAt)

        assertThat(correction).isEqualTo(Duration.ofMinutes(-10))
        assertThat(SyncRules.correct(sentAt.minusSeconds(30), correction, receivedAt)).isEqualTo(receivedAt.minusSeconds(30))
    }

    @Test
    fun `보정 뒤에도 받은 시각+5분보다 늦으면 받은 시각으로 자른다`() {
        val farFuture = receivedAt.plus(Duration.ofHours(1))

        assertThat(SyncRules.correct(farFuture, Duration.ZERO, receivedAt)).isEqualTo(receivedAt)
        assertThat(SyncRules.correct(receivedAt.plus(Duration.ofMinutes(5)), Duration.ZERO, receivedAt))
            .isEqualTo(receivedAt.plus(Duration.ofMinutes(5)))
    }

    @Test
    fun `기록 날짜 상한은 받은 시각의 UTC+14 날짜다`() {
        assertThat(SyncRules.latestRecordDate(Instant.parse("2026-01-01T09:59:59Z"))).isEqualTo(LocalDate.parse("2026-01-01"))
        assertThat(SyncRules.latestRecordDate(Instant.parse("2026-01-01T10:00:00Z"))).isEqualTo(LocalDate.parse("2026-01-02"))
    }
}
