package com.routinefit.server.architecture

import com.tngtech.archunit.core.domain.JavaClasses
import com.tngtech.archunit.core.importer.ClassFileImporter
import com.tngtech.archunit.core.importer.ImportOption
import com.tngtech.archunit.lang.ArchRule
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows

private const val PRODUCTION_ROOT = "com.routinefit.server"
private const val FIXTURE_ROOT = "$PRODUCTION_ROOT.archfixture"

class ServerArchitectureTest {
    // 표본이 운영 검사에 섞이면 안 되므로 테스트 클래스를 제외한다
    private val production: JavaClasses =
        ClassFileImporter()
            .withImportOption(ImportOption.DoNotIncludeTests())
            .importPackages(PRODUCTION_ROOT)

    private fun checkProduction(rule: ArchRule) = rule.allowEmptyShould(true).check(production)

    private fun assertCatches(
        rule: (String) -> ArchRule,
        fixture: String,
        violator: String,
    ) {
        val root = "$FIXTURE_ROOT.$fixture"
        val error = assertThrows<AssertionError> { rule(root).check(ClassFileImporter().importPackages(root)) }
        assertThat(error.message).contains(violator)
    }

    @Test
    fun `운영 클래스를 실제로 읽는다`() {
        assertThat(production.map { it.name })
            .contains("$PRODUCTION_ROOT.RoutineFitServerApplication")
            .noneMatch { it.startsWith(FIXTURE_ROOT) }
    }

    @Test
    fun `layerDirection - 운영 코드`() = checkProduction(layerDirection(PRODUCTION_ROOT))

    @Test
    fun `layerDirection - 위반 표본을 잡는다`() = assertCatches(::layerDirection, "layerdirection", "BadDomain")

    @Test
    fun `domainPurity - 운영 코드`() = checkProduction(domainPurity(PRODUCTION_ROOT))

    @Test
    fun `domainPurity - 위반 표본을 잡는다`() = assertCatches(::domainPurity, "domainpurity", "BadDomain")

    @Test
    fun `featureBoundary - 운영 코드`() = checkProduction(featureBoundary(PRODUCTION_ROOT))

    @Test
    fun `featureBoundary - 위반 표본을 잡는다`() = assertCatches(::featureBoundary, "featureboundary", "BadCaller")

    @Test
    fun `noSystemTime - 운영 코드`() = checkProduction(noSystemTime(PRODUCTION_ROOT))

    @Test
    fun `noSystemTime - 위반 표본을 잡는다`() = assertCatches(::noSystemTime, "nosystemtime", "BadClock")

    @Test
    fun `noFieldInjection - 운영 코드`() = checkProduction(noFieldInjection(PRODUCTION_ROOT))

    @Test
    fun `noFieldInjection - 위반 표본을 잡는다`() = assertCatches(::noFieldInjection, "nofieldinjection", "BadInjected")

    @Test
    fun `noStandardOutput - 운영 코드`() = checkProduction(noStandardOutput(PRODUCTION_ROOT))

    @Test
    fun `noStandardOutput - 위반 표본을 잡는다`() = assertCatches(::noStandardOutput, "nostandardoutput", "BadPrinter")
}
