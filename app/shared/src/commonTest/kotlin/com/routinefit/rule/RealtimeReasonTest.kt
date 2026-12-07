package com.routinefit.rule

import kotlin.test.Test
import kotlin.test.assertEquals

class RealtimeReasonTest {
    @Test
    fun realtimeReasonsAreExactlyThree() {
        assertEquals(
            listOf("WIDGET", "NOTIFICATION", "CHECK_FEEDBACK"),
            RealtimeReason.entries.map { it.name },
            "이유를 늘리려면 05 아키텍처 문서의 판정 원칙부터 바꾸라",
        )
    }
}
