package com.routinefit.server.support

import org.springframework.boot.test.context.TestConfiguration
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Primary
import java.time.Clock
import java.time.Duration
import java.time.Instant
import java.time.ZoneId
import java.time.ZoneOffset

// 테스트에서 시각을 고정하고 돌리는 Clock. 고정 시각에서 시작해 직접 옮길 때만 움직인다.
// 서버 요청 스레드가 읽으므로 @Volatile로 둔다
class MutableClock(
    @Volatile private var current: Instant = START,
    private val zone: ZoneId = ZoneOffset.UTC,
) : Clock() {
    override fun instant(): Instant = current

    override fun getZone(): ZoneId = zone

    override fun withZone(zone: ZoneId): Clock = MutableClock(current, zone)

    fun advance(duration: Duration) {
        current = current.plus(duration)
    }

    fun set(instant: Instant) {
        current = instant
    }

    companion object {
        val START: Instant = Instant.ofEpochSecond(1_700_000_000)
    }
}

@TestConfiguration(proxyBeanMethods = false)
class TestClockConfig {
    @Bean
    @Primary
    fun mutableClock(): MutableClock = MutableClock()
}
