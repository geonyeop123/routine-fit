package com.routinefit.architecture

import com.lemonappdev.konsist.api.container.KoScope
import com.lemonappdev.konsist.api.declaration.KoAnnotationDeclaration
import com.lemonappdev.konsist.api.declaration.KoBaseDeclaration
import com.lemonappdev.konsist.api.declaration.KoFileDeclaration
import com.lemonappdev.konsist.api.declaration.KoFunctionDeclaration
import com.lemonappdev.konsist.api.provider.modifier.KoVisibilityModifierProvider
import java.io.File

private const val RULE_PACKAGE = "com.routinefit.rule"
private const val ROOT_PACKAGE = "com.routinefit.root"
private val ALLOWED_RULE_IMPORTS = listOf("kotlin.", "kotlinx.datetime.", RULE_PACKAGE)
private val FORBIDDEN_DATE_MEMBERS =
    setOf("plus", "minus", "daysUntil", "monthsUntil", "yearsUntil", "until", "periodUntil", "DatePeriod", "DateTimePeriod", "DateTimeUnit")

private val CLOCK_TYPES = setOf("kotlin.time.Clock", "kotlinx.datetime.Clock")

private fun KoFileDeclaration.packageName(): String = packagee?.name.orEmpty()

private fun KoFileDeclaration.inPackage(name: String): Boolean = packageName() == name || packageName().startsWith("$name.")

private fun KoFileDeclaration.location(): String = File(path).relativeTo(appRoot).path.replace('\\', '/')

private fun fail(
    title: String,
    violations: List<String>,
    guide: String,
): Nothing = throw AssertionError("$title\n" + violations.joinToString("\n") { "  - $it" } + "\n$guide")

private fun KoScope.ruleFiles() = files.filter { it.inPackage(RULE_PACKAGE) }

private fun isAllowedRuleImport(name: String) =
    ALLOWED_RULE_IMPORTS.any { if (it.endsWith(".")) name.startsWith(it) else name == it || name.startsWith("$it.") }

fun ruleImportsAllowlist(scope: KoScope) {
    val violations =
        scope.ruleFiles().flatMap { file ->
            file.imports.filterNot { isAllowedRuleImport(it.name) }.map { "${file.location()}: import ${it.name}" }
        }
    if (violations.isNotEmpty()) {
        fail(
            "rule 패키지는 kotlin., kotlinx.datetime., com.routinefit.rule 밖의 import를 쓸 수 없습니다.",
            violations,
            "순수 계산만 rule에 두세요. 다른 계층이 필요하면 값을 인자로 받도록 바꾸세요.",
        )
    }
}

fun ruleHasNoThresholdProperties(scope: KoScope) {
    val violations =
        scope.ruleFiles().flatMap { file ->
            file
                .properties(includeNested = true)
                .filterNot { it.isConstructorDefined }
                .map { "${file.location()}: 프로퍼티 ${it.name}" }
        }
    if (violations.isNotEmpty()) {
        fail(
            "rule 패키지에는 주 생성자 밖의 프로퍼티(최상위·object·companion·클래스 본문)를 둘 수 없습니다.",
            violations,
            "기준값은 인자로 받으세요. 서버가 내려주는 설정값을 그대로 전달하면 됩니다. 계산은 함수로 두세요.",
        )
    }
}

private const val DATETIME = "kotlinx.datetime."
private val FORBIDDEN_FQ_TYPES = Regex("""kotlinx\.datetime\.(DatePeriod|DateTimePeriod|DateTimeUnit)\b""")

fun dateArithmeticOnlyInRule(scope: KoScope) {
    val violations =
        scope.files.filterNot { it.inPackage(RULE_PACKAGE) }.flatMap { file ->
            val imports =
                file.imports
                    .filter {
                        val name = it.name.removeSuffix(".*")
                        (it.isWildcard && name == "kotlinx.datetime") ||
                            (name.startsWith(DATETIME) && name.removePrefix(DATETIME).substringBefore('.') in FORBIDDEN_DATE_MEMBERS)
                    }.map { "${file.location()}: import ${it.name.removeSuffix(".*")}${if (it.isWildcard) ".*" else ""}" }
            val body =
                file.text
                    .lines()
                    .filterNot { it.trimStart().startsWith("import ") }
                    .joinToString("\n")
            val qualified =
                FORBIDDEN_FQ_TYPES
                    .findAll(body)
                    .map { it.value }
                    .distinct()
                    .map { "${file.location()}: 완전한 이름 사용 $it" }
                    .toList()
            imports + qualified
        }
    if (violations.isNotEmpty()) {
        fail(
            "rule 밖에서는 날짜 계산(kotlinx.datetime의 plus, until, Period, Unit 등)을 쓸 수 없습니다.",
            violations,
            "날짜 판정은 서버 값을 쓰세요. 실시간으로 꼭 필요하면 com.routinefit.rule 패키지에 @Realtime을 붙여 두세요.",
        )
    }
}

fun noJavaTime(scope: KoScope) {
    val violations =
        scope.files
            .filter { file -> file.imports.any { it.name.startsWith("java.time") } || file.text.contains("java.time.") }
            .map { "${it.location()}: java.time 사용" }
    if (violations.isNotEmpty()) {
        fail(
            "java.time은 쓸 수 없습니다(멀티플랫폼 공통 코드와 맞지 않습니다).",
            violations,
            "kotlinx.datetime 타입을 쓰되, 날짜 계산은 서버 값을 받으세요.",
        )
    }
}

fun systemClockOnlyInRoot(scope: KoScope) {
    val outside = scope.files.filterNot { it.inPackage(ROOT_PACKAGE) }
    val direct =
        outside
            .filter { it.text.contains("Clock.System") || it.text.contains("currentTimeMillis") }
            .map { "${it.location()}: Clock.System 또는 currentTimeMillis 사용" }
    val aliased =
        outside.flatMap { file ->
            file.imports
                .filter { it.alias != null && it.name in CLOCK_TYPES }
                .map { "${file.location()}: Clock 별칭 import ${it.name} as ${it.alias}" }
        }
    val violations = direct + aliased
    if (violations.isNotEmpty()) {
        fail(
            "시스템 시계는 com.routinefit.root 패키지에서만 읽을 수 있습니다.",
            violations,
            "시계는 인자로 받으세요(Clock 또는 현재 시각 값).",
        )
    }
}

// ---- 실시간 경계 ----

private fun KoBaseDeclaration.hiddenFromPublic(): Boolean =
    (this as? KoVisibilityModifierProvider)?.let { it.hasPrivateModifier || it.hasInternalModifier || it.hasProtectedModifier } ?: false

private fun KoFunctionDeclaration.enclosingTypes(): List<KoBaseDeclaration> {
    val result = mutableListOf<KoBaseDeclaration>()
    var current: KoBaseDeclaration? = containingDeclaration
    while (current != null && current !is KoFileDeclaration) {
        result += current
        current = (current as? com.lemonappdev.konsist.api.provider.KoContainingDeclarationProvider)?.containingDeclaration
    }
    return result
}

private fun KoBaseDeclaration.simpleName(): String = (this as? com.lemonappdev.konsist.api.provider.KoNameProvider)?.name.orEmpty()

private fun KoFunctionDeclaration.qualifiedName(): String =
    (
        listOf(
            packagee?.name.orEmpty(),
        ) + enclosingTypes().reversed().map { it.simpleName() } + name
    ).filter { it.isNotEmpty() }.joinToString(".")

private fun KoFunctionDeclaration.isPubliclyVisible(): Boolean = !hiddenFromPublic() && enclosingTypes().none { it.hiddenFromPublic() }

private fun KoScope.ruleFunctions(): List<KoFunctionDeclaration> =
    ruleFiles().flatMap { it.functions(includeNested = true, includeLocal = false) }

private fun KoAnnotationDeclaration.argument(
    name: String,
    index: Int,
): String? {
    val named = arguments.firstOrNull { it.name == name }
    val arg = named ?: arguments.getOrNull(index)?.takeIf { it.name.isBlank() || it.name == name }
    return arg?.value?.trim()?.removeSurrounding("\"")
}

private fun KoFunctionDeclaration.realtime(): KoAnnotationDeclaration? =
    annotations.firstOrNull {
        it.name.substringAfterLast('.') ==
            "Realtime"
    }

fun ruleRealtimeFunctionsAnnotated(scope: KoScope) {
    val violations =
        scope.ruleFunctions().filter { it.isPubliclyVisible() && !it.hasOverrideModifier }.mapNotNull { function ->
            val realtime = function.realtime()
            val where = "${function.containingFile.location()}: ${function.qualifiedName()}"
            when {
                realtime == null -> "$where 에 @Realtime이 없습니다"
                realtime.argument("confirmedBy", 1).isNullOrBlank() -> "$where 의 @Realtime confirmedBy가 비어 있습니다"
                else -> null
            }
        }
    if (violations.isNotEmpty()) {
        fail(
            "rule 패키지의 공개 함수는 @Realtime(reason, confirmedBy)이 있어야 합니다.",
            violations,
            "실시간 이유가 없다면 서버 판정으로 옮기고 동기화 응답 필드로 받으세요. 있다면 reason과 서버 확정 필드(confirmedBy)를 채우세요.",
        )
    }
}

private val EXPECTED_REASONS = setOf("WIDGET", "NOTIFICATION", "CHECK_FEEDBACK")

fun realtimeReasonConstantsFixed(scope: KoScope) {
    val enums =
        scope
            .classes(includeNested = true, includeLocal = false)
            .filter { it.name == "RealtimeReason" && it.hasEnumModifier }
    val guide = "새 실시간 이유가 필요하면 먼저 설계를 합의하고, 이 규칙과 문서를 함께 바꾸세요."
    if (enums.size != 1) {
        fail(
            "RealtimeReason enum은 범위 안에 정확히 하나여야 합니다(찾은 수: ${enums.size}).",
            enums.map { it.containingFile.location() },
            guide,
        )
    }
    val enum = enums.single()
    val names = enum.enumConstants.map { it.name }
    if (names.toSet() != EXPECTED_REASONS || names.size != EXPECTED_REASONS.size) {
        fail(
            "RealtimeReason 상수는 ${EXPECTED_REASONS.joinToString(", ")} 세 개로 고정입니다.",
            listOf("${enum.containingFile.location()}: ${names.joinToString(", ")}"),
            guide,
        )
    }
}

// ---- 래칫 ----

private fun realtimeLines(scope: KoScope): List<String> =
    scope.files
        .flatMap { it.functions(includeNested = true, includeLocal = false) }
        .mapNotNull { function ->
            val realtime = function.realtime() ?: return@mapNotNull null
            val reason = realtime.argument("reason", 0).orEmpty().substringAfterLast('.')
            "${function.qualifiedName()} | $reason | ${realtime.argument("confirmedBy", 1).orEmpty()}"
        }.sorted()

fun realtimeRulesMatchFile(
    scope: KoScope,
    expected: File,
) {
    val actual = realtimeLines(scope)
    val expectedLines =
        expected
            .readLines()
            .map { it.trim() }
            .filter { it.isNotEmpty() && !it.startsWith("#") }
            .sorted()
    if (actual != expectedLines) {
        val newContent = actual.joinToString("\n", postfix = if (actual.isEmpty()) "" else "\n")
        throw AssertionError(
            "앱 규칙 목록이 바뀌었습니다. 실시간 이유가 맞는지 확인하고 파일을 아래 내용으로 바꾸세요\n" +
                "파일: ${expected.path}\n" +
                "(주석 줄은 유지해도 됩니다)\n" +
                "----- 새 내용 -----\n$newContent----- 끝 -----",
        )
    }
}
