package com.routinefit.server.architecture

import com.tngtech.archunit.base.DescribedPredicate
import com.tngtech.archunit.core.domain.JavaClass
import com.tngtech.archunit.core.domain.JavaFieldAccess
import com.tngtech.archunit.core.domain.JavaMethodCall
import com.tngtech.archunit.lang.ArchCondition
import com.tngtech.archunit.lang.ArchRule
import com.tngtech.archunit.lang.ConditionEvents
import com.tngtech.archunit.lang.SimpleConditionEvent
import com.tngtech.archunit.lang.syntax.ArchRuleDefinition.classes
import com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses
import com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noFields
import com.tngtech.archunit.library.Architectures.layeredArchitecture

// 패키지는 <root>.<기능>.<계층> 형태다
private val LAYERS = setOf("web", "application", "domain", "persistence")

// web은 누구도 접근하지 않고, 다른 기능은 application으로만 부른다
private val NON_ENTRY_LAYERS = setOf("web", "domain", "persistence")

fun layerDirection(root: String): ArchRule =
    layeredArchitecture()
        .consideringOnlyDependenciesInLayers()
        .withOptionalLayers(true)
        .layer("web")
        .definedBy("$root.*.web..")
        .layer("application")
        .definedBy("$root.*.application..")
        .layer("domain")
        .definedBy("$root.*.domain..")
        .layer("persistence")
        .definedBy("$root.*.persistence..")
        .whereLayer("web")
        .mayNotBeAccessedByAnyLayer()
        .whereLayer("application")
        .mayOnlyBeAccessedByLayers("web")
        .whereLayer("persistence")
        .mayNotBeAccessedByAnyLayer()
        .because(
            "계층 방향은 web → application → domain ← persistence 이다. " +
                "domain은 바깥 계층을 참조하지 말고, persistence는 domain 인터페이스를 구현해 주입받게 하라",
        )

fun domainPurity(root: String): ArchRule =
    noClasses()
        .that()
        .resideInAPackage("$root..domain..")
        .should()
        .dependOnClassesThat()
        .resideInAnyPackage(
            "org.springframework..",
            "java.sql..",
            "javax.sql..",
            "tools.jackson..",
            "com.fasterxml.jackson..",
            "jakarta.persistence..",
        ).because(
            "domain은 프레임워크·DB·직렬화 타입을 몰라야 한다. " +
                "해당 타입은 persistence·web 계층으로 옮기고 domain에는 순수 Kotlin 타입만 남겨라",
        )

fun featureBoundary(root: String): ArchRule {
    val condition =
        object : ArchCondition<JavaClass>("다른 기능의 web·domain·persistence를 참조하지 않는다") {
            override fun check(
                item: JavaClass,
                events: ConditionEvents,
            ) {
                val origin = featureAndLayer(root, item.packageName) ?: return
                if (origin.second !in LAYERS) return
                item.directDependenciesFromSelf.forEach { dependency ->
                    val target = featureAndLayer(root, dependency.targetClass.packageName) ?: return@forEach
                    if (target.first != origin.first && target.second in NON_ENTRY_LAYERS) {
                        events.add(SimpleConditionEvent.violated(dependency, dependency.description))
                    }
                }
            }
        }
    return classes()
        .should(condition)
        .because("다른 기능은 application 계층으로만 호출할 수 있다. 필요한 동작을 상대 기능의 application에 노출하고 그것을 사용하라")
}

private fun featureAndLayer(
    root: String,
    packageName: String,
): Pair<String, String>? {
    if (!packageName.startsWith("$root.")) return null
    val segments = packageName.removePrefix("$root.").split('.')
    return if (segments.size >= 2) segments[0] to segments[1] else null
}

private val TIME_CLASSES =
    setOf(
        "java.time.LocalDate",
        "java.time.LocalDateTime",
        "java.time.LocalTime",
        "java.time.Instant",
        "java.time.ZonedDateTime",
        "java.time.OffsetDateTime",
        "java.time.Year",
        "java.time.YearMonth",
    )

private val SYSTEM_TIME_CALL: DescribedPredicate<JavaMethodCall> =
    DescribedPredicate.describe("시스템 시각을 읽는 호출") { call ->
        val owner = call.target.owner.fullName
        val name = call.target.name
        // now(Clock)은 주입받은 시계를 쓰는 올바른 방식이므로 허용한다
        (owner in TIME_CLASSES && name == "now" && call.target.rawParameterTypes.none { it.name == "java.time.Clock" }) ||
            (owner == "java.lang.System" && name == "currentTimeMillis") ||
            (owner == "java.time.Clock" && (name == "systemUTC" || name == "systemDefaultZone" || name == "system"))
    }

fun noSystemTime(root: String): ArchRule =
    noClasses()
        .that()
        .resideOutsideOfPackage("$root.config..")
        .should()
        .callMethodWhere(SYSTEM_TIME_CALL)
        .because("시각은 주입받은 Clock으로 읽어라. 시스템 시각을 직접 읽으면 테스트에서 고정할 수 없다")

fun noFieldInjection(root: String): ArchRule =
    noFields()
        .that()
        .areDeclaredInClassesThat()
        .resideInAPackage("$root..")
        .should()
        .beAnnotatedWith("org.springframework.beans.factory.annotation.Autowired")
        .orShould()
        .beAnnotatedWith("jakarta.inject.Inject")
        .because("필드 주입 대신 생성자 주입을 써라. 의존성이 드러나고 테스트에서 직접 만들 수 있다")

private val STANDARD_STREAM_ACCESS: DescribedPredicate<JavaFieldAccess> =
    DescribedPredicate.describe("System.out·System.err 접근") { access ->
        access.target.owner.fullName == "java.lang.System" && access.target.name in setOf("out", "err")
    }

private val PRINT_STACK_TRACE_CALL: DescribedPredicate<JavaMethodCall> =
    DescribedPredicate.describe("printStackTrace() 호출") { call ->
        val target = call.target
        target.name == "printStackTrace" && target.rawParameterTypes.isEmpty() &&
            target.owner.isAssignableTo(Throwable::class.java)
    }

fun noStandardOutput(root: String): ArchRule =
    noClasses()
        .that()
        .resideInAPackage("$root..")
        .should()
        .accessFieldWhere(STANDARD_STREAM_ACCESS)
        .orShould()
        .callMethodWhere(PRINT_STACK_TRACE_CALL)
        .because("표준 출력 대신 로거(SLF4J)를 써라. 로그 수준과 출력 대상을 설정으로 제어할 수 있다")
