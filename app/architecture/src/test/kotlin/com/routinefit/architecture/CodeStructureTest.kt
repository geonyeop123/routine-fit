package com.routinefit.architecture

import kotlin.test.Test
import kotlin.test.assertTrue

class CodeStructureTest {
    @Test
    fun `운영 범위가 commonMain의 App 파일을 포함한다`() {
        val paths = productionScope().files.map { it.path.replace('\\', '/') }
        assertTrue(paths.any { it.endsWith("com/routinefit/App.kt") }, "운영 범위에 App.kt가 없습니다: $paths")
    }

    @Test
    fun `운영 소스가 모든 구조 규칙을 통과한다`() {
        val scope = productionScope()
        ruleImportsAllowlist(scope)
        ruleHasNoThresholdProperties(scope)
        dateArithmeticOnlyInRule(scope)
        noJavaTime(scope)
        systemClockOnlyInRoot(scope)
    }

    @Test
    fun `rule 패키지의 허용 목록 밖 import를 잡는다`() =
        assertRuleFails(
            expected = listOf("BadImport.kt", "java.util.UUID", "com.routinefit.feature.Other", "kotlin.", "kotlinx.datetime."),
            absent = listOf("kotlin.math.max", "kotlinx.datetime.LocalDate"),
        ) { ruleImportsAllowlist(fixtureScope("imports")) }

    @Test
    fun `rule 패키지의 기준값 프로퍼티를 잡는다`() =
        assertRuleFails(
            expected =
                listOf(
                    "BadThresholds.kt",
                    "TopLevelLimit",
                    "objectLimit",
                    "COMPANION_LIMIT",
                    "기준값은 인자로",
                    "서버가 내려주는 설정값",
                    "BadClassBody.kt",
                    "bodyLimit",
                    "brokenGetter",
                ),
            absent = listOf("allowedCtorProperty"),
        ) { ruleHasNoThresholdProperties(fixtureScope("thresholds")) }

    @Test
    fun `rule 밖의 날짜 계산 import를 잡는다`() =
        assertRuleFails(
            expected =
                listOf(
                    "BadDateArith.kt",
                    "kotlinx.datetime.DatePeriod",
                    "kotlinx.datetime.daysUntil",
                    "kotlinx.datetime.plus",
                    "kotlinx.datetime.*",
                    "서버 값",
                    "@Realtime",
                    "BadNestedImport.kt",
                    "kotlinx.datetime.DateTimeUnit.Companion.DAY",
                    "kotlinx.datetime.DateTimeUnit.DayBased",
                    "kotlinx.datetime.minus",
                    "BadQualified.kt",
                    "kotlinx.datetime.DatePeriod",
                    "kotlinx.datetime.DateTimeUnit",
                ),
            absent = listOf("kotlinx.datetime.LocalDate"),
        ) { dateArithmeticOnlyInRule(fixtureScope("datearith")) }

    @Test
    fun `java time 사용을 잡는다`() =
        assertRuleFails(
            expected = listOf("BadJavaTime.kt", "java.time"),
        ) { noJavaTime(fixtureScope("javatime")) }

    @Test
    fun `root 밖의 시스템 시계 사용을 잡는다`() =
        assertRuleFails(
            expected =
                listOf(
                    "BadClock.kt",
                    "Clock.System",
                    "currentTimeMillis",
                    "시계는 인자로",
                    "BadClockAlias.kt",
                    "kotlin.time.Clock as SystemTimeSource",
                ),
            absent = listOf("AllowedClock.kt"),
        ) { systemClockOnlyInRoot(fixtureScope("clock")) }
}
