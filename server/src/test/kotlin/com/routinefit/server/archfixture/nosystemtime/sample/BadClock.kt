package com.routinefit.server.archfixture.nosystemtime.sample

import java.time.LocalDate

// 시스템 시각을 직접 읽는 위반
class BadClock {
    fun today(): LocalDate = LocalDate.now()
}
