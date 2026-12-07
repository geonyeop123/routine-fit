package com.routinefit.architecture

import kotlin.test.Test

class RealtimeBoundaryTest {
    @Test
    fun `운영 소스의 rule 공개 함수가 모두 Realtime을 갖는다`() = ruleRealtimeFunctionsAnnotated(productionScope())

    @Test
    fun `Realtime이 없는 공개 함수와 빈 confirmedBy를 잡는다`() =
        assertRuleFails(
            expected =
                listOf(
                    "서버 판정으로 옮기고 동기화 응답 필드로 받으세요",
                    "Samples.kt",
                    "missingAnnotation",
                    "blankConfirmedBy",
                    "blankPositional",
                    "Holder.memberMissing",
                    "Singleton.objectMissing",
                    "WithCompanionFns.Companion.companionMissing",
                    "WithCompanionFns.Nested.nestedMissing",
                    "qualifiedBlank",
                ),
            absent =
                listOf(
                    "okNamed",
                    "okPositional",
                    "privateIsIgnored",
                    "internalIsIgnored",
                    "memberOk",
                    "memberPrivate",
                    "hiddenMember",
                    "toString",
                    "equals",
                    "hashCode",
                    "objectOk",
                    "protectedIgnored",
                    "qualifiedOk",
                ),
        ) { ruleRealtimeFunctionsAnnotated(fixtureScope("realtime")) }

    @Test
    fun `운영 소스의 RealtimeReason 상수가 고정된 세 개다`() = realtimeReasonConstantsFixed(productionScope())

    @Test
    fun `RealtimeReason 상수가 늘면 잡는다`() =
        assertRuleFails(
            expected = listOf("ExtraReason.kt", "BACKGROUND_SYNC", "WIDGET, NOTIFICATION, CHECK_FEEDBACK"),
        ) { realtimeReasonConstantsFixed(fixtureScope("realtimeenum")) }

    @Test
    fun `RealtimeReason enum이 범위에 없으면 잡는다`() =
        assertRuleFails(
            expected = listOf("정확히 하나", "찾은 수: 0"),
        ) { realtimeReasonConstantsFixed(fixtureScope("empty")) }
}
