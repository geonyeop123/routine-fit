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

private val productionModules = listOf("shared", "androidApp")

/** 소스 세트 디렉터리 중 main 또는 이름이 Main으로 끝나는 것(commonMain, androidMain, iosMain 등). 테스트 소스 세트는 Test로 끝나 걸리지 않는다. */
private fun productionDirs(): List<String> =
    productionModules.flatMap { module ->
        File(appRoot, "$module/src")
            .listFiles { dir -> dir.isDirectory && (dir.name == "main" || dir.name.endsWith("Main")) }
            .orEmpty()
            .map { it.relativeTo(appRoot).path.replace('\\', '/') }
            .sorted()
    }

/** 운영 소스(테스트 소스 세트 제외). */
fun productionScope(): KoScope = productionDirs().map(::scopeOf).reduce(KoScope::plus)

/** 규칙 위반 표본 소스. 컴파일하지 않고 Konsist만 읽는다. */
fun fixtureScope(name: String): KoScope = scopeOf("architecture/fixtures/$name")

fun realtimeRulesFile(): File = File(appRoot, "architecture/realtime-rules.txt")

fun fixtureFile(path: String): File = File(appRoot, "architecture/fixtures/$path")

// Konsist는 상대 경로를 Gradle 루트(appRoot) 기준으로 해석한다
private fun scopeOf(relativePath: String): KoScope = Konsist.scopeFromDirectory(relativePath)
