import org.jetbrains.kotlin.gradle.dsl.JvmTarget
import org.jetbrains.kotlin.gradle.targets.native.tasks.KotlinNativeSimulatorTest

plugins {
    alias(libs.plugins.kotlinMultiplatform)
    alias(libs.plugins.androidMultiplatformLibrary)
    alias(libs.plugins.composeMultiplatform)
    alias(libs.plugins.composeCompiler)
    alias(libs.plugins.kotlinSerialization)
    alias(libs.plugins.sqldelight)
}

sqldelight {
    databases {
        create("RoutineFitDatabase") {
            packageName.set("com.routinefit.data.db")
        }
    }
}

kotlin {
    compilerOptions {
        allWarningsAsErrors = true
    }

    listOf(
        iosArm64(),
        iosSimulatorArm64(),
    ).forEach { iosTarget ->
        iosTarget.binaries.framework {
            baseName = "Shared"
            isStatic = true
        }
    }

    // 키체인 테스트는 entitlement가 있어야 시뮬레이터에서 돈다(-34018). 테스트 실행 파일에만 넣는다
    iosSimulatorArm64().binaries.getTest("DEBUG").linkerOpts(
        "-sectcreate",
        "__TEXT",
        "__entitlements",
        file("ios-test.entitlements").absolutePath,
    )

    androidLibrary {
        namespace = "com.routinefit.shared"
        compileSdk {
            version =
                release(
                    libs.versions.android.compileSdk
                        .get()
                        .toInt(),
                ) {
                    minorApiLevel =
                        libs.versions.android.compileSdkMinor
                            .get()
                            .toInt()
                }
        }
        minSdk =
            libs.versions.android.minSdk
                .get()
                .toInt()

        compilerOptions {
            jvmTarget = JvmTarget.JVM_17
        }

        withHostTest {}
    }

    sourceSets {
        commonMain.dependencies {
            implementation(libs.compose.runtime)
            implementation(libs.compose.foundation)
            implementation(libs.compose.material3)
            implementation(libs.compose.ui)
            implementation(libs.kotlinx.coroutines.core)
            implementation(libs.kotlinx.datetime)
            implementation(libs.kotlinx.serialization.json)
            implementation(libs.ktor.client.auth)
            implementation(libs.ktor.client.content.negotiation)
            implementation(libs.ktor.client.core)
            implementation(libs.ktor.serialization.kotlinx.json)
            implementation(libs.sqldelight.coroutines)
        }
        androidMain.dependencies {
            implementation(libs.ktor.client.okhttp)
            implementation(libs.sqldelight.android.driver)
        }
        iosMain.dependencies {
            implementation(libs.ktor.client.darwin)
            implementation(libs.sqldelight.native.driver)
        }
        getByName("androidHostTest").dependencies {
            implementation(libs.sqldelight.sqlite.driver)
        }
        commonTest.dependencies {
            implementation(kotlin("test"))
            implementation(libs.kotlinx.coroutines.test)
            implementation(libs.ktor.client.mock)
        }
    }
}

// 키체인은 부팅된 시뮬레이터에서만 동작한다. 기본 실행(--standalone)에서는 키체인 테스트가 실패한다.
// 부팅한 기기의 UDID를 -Proutinefit.iosTestDevice=<UDID>로 넘기면 그 기기에서 돈다(CI ios job).
providers.gradleProperty("routinefit.iosTestDevice").orNull?.let { udid ->
    tasks.withType<KotlinNativeSimulatorTest>().configureEach {
        standalone.set(false)
        device.set(udid)
    }
}
