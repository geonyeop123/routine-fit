package com.routinefit.server.archfixture.nosystemtimeok.sample

import java.time.Clock
import java.time.LocalDate

// 주입받은 Clock으로 읽는 것은 허용
class GoodClock(
    private val clock: Clock,
) {
    fun today(): LocalDate = LocalDate.now(clock)
}
