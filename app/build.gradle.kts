plugins {
    alias(libs.plugins.androidApplication) apply false
    alias(libs.plugins.androidMultiplatformLibrary) apply false
    alias(libs.plugins.composeCompiler) apply false
    alias(libs.plugins.composeMultiplatform) apply false
    alias(libs.plugins.kotlinJvm) apply false
    alias(libs.plugins.kotlinMultiplatform) apply false
    alias(libs.plugins.kotlinSerialization) apply false
    alias(libs.plugins.spotless)
}

spotless {
    kotlinGradle {
        target("**/*.gradle.kts")
        targetExclude("**/build/**")
        ktlint(libs.versions.ktlint.get())
    }
}

// 이후 추가되는 모듈도 자동으로 포맷 검사 대상이 되도록 모든 하위 프로젝트에 적용한다
subprojects {
    pluginManager.apply("com.diffplug.spotless")
    extensions.configure<com.diffplug.gradle.spotless.SpotlessExtension> {
        kotlin {
            target("src/**/*.kt")
            ktlint(libs.versions.ktlint.get())
        }
    }
}

tasks.register("lint") {
    group = "verification"
    description = "포맷 검사와 경고 없는 컴파일을 확인한다"
    dependsOn(
        subprojects.map { "${it.path}:spotlessCheck" },
        "spotlessCheck",
        ":shared:compileAndroidMain",
        ":androidApp:compileDebugKotlin",
        ":architecture:test",
    )
}
