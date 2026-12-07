package com.routinefit.server.archfixture.nosystemtime.sample

import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

// 시스템 시각을 직접 읽는 위반들
class BadClock {
    fun today(): LocalDate = LocalDate.now()

    fun todayInZone(): LocalDate = LocalDate.now(ZoneId.of("UTC"))

    fun instant(): Instant = Instant.now()

    fun millis(): Long = System.currentTimeMillis()

    fun utc(): Clock = Clock.systemUTC()
}
