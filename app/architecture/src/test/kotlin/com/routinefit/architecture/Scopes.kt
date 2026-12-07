package com.routinefit.architecture

import com.lemonappdev.konsist.api.Konsist
import com.lemonappdev.konsist.api.container.KoScope
import java.io.File

/** Gradle 루트(settings.gradle.kts가 있는 디렉터리). 테스트 작업 디렉터리와 무관하게 찾는다. */
val appRoot: File by lazy {
    generateSequence(File("").absoluteFile) { it.parentFile }
        .firstOrNull { File(it, "settings.gradle.kts").isFile }
        ?: error("settings.gradle.kts를 찾지 못했습니다. app 디렉터리 아래에서 실행하세요.")
}

private val productionDirs =
    listOf(
        "shared/src/commonMain",
        "shared/src/androidMain",
        "shared/src/iosMain",
        "androidApp/src/main",
    )

/** 운영 소스(테스트 소스 세트 제외). 없는 디렉터리는 건너뛴다. */
fun productionScope(): KoScope = productionDirs.filter { File(appRoot, it).isDirectory }.map(::scopeOf).reduce(KoScope::plus)

/** 규칙 위반 표본 소스. 컴파일하지 않고 Konsist만 읽는다. */
fun fixtureScope(name: String): KoScope = scopeOf("architecture/fixtures/$name")

fun realtimeRulesFile(): File = File(appRoot, "architecture/realtime-rules.txt")

fun fixtureFile(path: String): File = File(appRoot, "architecture/fixtures/$path")

// Konsist는 상대 경로를 Gradle 루트 기준으로 해석한다
private fun scopeOf(relativePath: String): KoScope = Konsist.scopeFromDirectory(relativePath)
