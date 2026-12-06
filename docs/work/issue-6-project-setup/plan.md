# 프로젝트 구성(기획 저장소 #6) — plan

- 설계: [design.md](design.md), 완료 기준: [dod.md](dod.md) (FROZEN 2026-12-06)
- 모든 경로는 저장소 루트 기준이다. `app/`과 `server/`는 서로 독립된 Gradle 빌드다.
- 테스트 실행 예산: 태스크 중에는 태스크의 검증 명령만 돌린다. 전체 검증(AC1~AC7)은 모든 태스크가 끝난 뒤 컨트롤러가 한 번 돌린다.

## Task 1. 루트 정리

**파일**
- `.gitignore` (신규): Gradle(`.gradle/`, `build/`, `.kotlin/`), IDE(`.idea/`, `*.iml`), `local.properties`, macOS(`.DS_Store`), Xcode(`xcuserdata/`, `*.xcodeproj/*` 중 `project.pbxproj`·`project.xcworkspace`·`xcshareddata` 제외), `.worktrees/`. 비밀값 규칙은 넣지 않는다(기획 저장소 #8).
- `README.md` (수정): 한 줄 소개 + 디렉터리 표(`app/`·`server/`·`web/`·`docs/`) + 각 빌드의 실행 명령(서버 `bootRun`·`build`, 앱 `assembleDebug`, iOS는 Xcode로 `app/iosApp` 열기) + 필요한 도구(JDK 21, Docker, Android SDK, macOS의 Xcode).
- `web/README.md` (신규): 개인정보처리방침·이용약관 정적 페이지 자리, #12에서 만든다는 한 문단.

**DoD**: AC7(일부)
**검증**: `git status --porcelain` 로 새 파일만 보이는지 본다.

## Task 2. 서버 골격 (`server/`)

**파일**
- Gradle wrapper 9.9.3 (`gradlew`, `gradlew.bat`, `gradle/wrapper/*`)
- `settings.gradle.kts`: `rootProject.name = "routinefit-server"`
- `gradle/libs.versions.toml`: kotlin 2.5.0, spring-boot 4.2.0, dependency-management 플러그인
- `build.gradle.kts`: 플러그인 `kotlin("jvm")`, `kotlin("plugin.spring")`, `org.springframework.boot`, `io.spring.dependency-management`. `java.toolchain` 21, `kotlin { compilerOptions { freeCompilerArgs.add("-Xjsr305=strict") } }`.
  - 의존성: `spring-boot-starter-webmvc`, `spring-boot-starter-actuator`, `spring-boot-starter-jdbc`, `spring-boot-starter-flyway`(Boot 4 모듈 이름, 없으면 `flyway-core`), `flyway-database-postgresql`, `jackson-module-kotlin`(Boot 4는 Jackson 3: `tools.jackson.module:jackson-module-kotlin`), `kotlin-reflect`, runtime `postgresql`, developmentOnly `spring-boot-docker-compose`
  - 테스트: `spring-boot-starter-test`(+ Boot 4의 webmvc 테스트 모듈), `spring-boot-testcontainers`, `org.testcontainers:testcontainers-postgresql`(Testcontainers 2 아티팩트 이름), JUnit Platform
- `src/main/kotlin/com/routinefit/server/RoutineFitServerApplication.kt`: `@SpringBootApplication` + `main`
- `src/main/resources/application.yaml`: `spring.application.name`, actuator health `show-components: always`(health 응답에 `components.db`가 나와야 한다), `spring.flyway.locations: classpath:db/migration`
- `src/main/resources/db/migration/` : 빈 디렉터리 유지용 `.gitkeep`. 테이블은 만들지 않는다
- `compose.yaml`: `postgres:17` 서비스 하나, 포트 5432, DB·사용자·비밀번호 `routinefit`(로컬 전용 값)
- `src/test/kotlin/com/routinefit/server/HealthEndpointTest.kt`
  - `@SpringBootTest(webEnvironment = RANDOM_PORT)` + `@Testcontainers`, `@Container @ServiceConnection val postgres = PostgreSQLContainer("postgres:17")`
  - 테스트 `health reports UP with database`: `GET /actuator/health` → 200, body `status == "UP"`, `components.db.status == "UP"`
  - 테스트 중에는 docker compose 자동 기동을 끈다(`spring.docker.compose.skip.in-tests` 기본값 확인)

**순서 (RED 먼저)**: 테스트와 앱을 actuator 없이 먼저 만들어 `HealthEndpointTest`가 404로 실패하는 것을 증거 로그에 남긴 뒤 actuator를 넣는다.

**DoD**: AC1, AC2
**검증**: `./server/gradlew -p server test --tests '*HealthEndpointTest'`

## Task 3. 앱 골격 (`app/`)

**파일**
- Gradle wrapper 9.9.3, `settings.gradle.kts`(`rootProject.name = "routinefit-app"`, `include(":shared", ":androidApp")`, google 저장소 그룹 필터, foojay 툴체인 리졸버, `TYPESAFE_PROJECT_ACCESSORS`), `build.gradle.kts`(플러그인 apply false), `gradle.properties`(JVM 메모리, configuration cache, `android.useAndroidX`), `gradle/libs.versions.toml`
  - 버전: kotlin 2.5.0, compose-multiplatform 1.13.0, agp 9.5.3, compileSdk·targetSdk 37, minSdk 26, androidx-activity 1.13.0, compose material3(CMP 1.13과 짝인 버전)
- `shared/build.gradle.kts`: `kotlinMultiplatform` + `com.android.kotlin.multiplatform.library` + `org.jetbrains.compose` + compose 컴파일러.
  - `androidLibrary { namespace = "com.routinefit.shared"; compileSdk; minSdk }`, `iosArm64()`·`iosSimulatorArm64()` framework `baseName = "Shared"`, `isStatic = true`
  - commonMain: compose runtime·foundation·material3·ui
- `shared/src/commonMain/kotlin/com/routinefit/App.kt`: `@Composable fun App()` — `MaterialTheme` 안에 가운데 정렬 텍스트 "루틴핏"
- `shared/src/iosMain/kotlin/com/routinefit/MainViewController.kt`: `fun MainViewController() = ComposeUIViewController { App() }`
- `androidApp/build.gradle.kts`: `com.android.application` + compose 컴파일러, `namespace = applicationId = "com.routinefit.app"`, minSdk 26, targetSdk 37, `versionCode 1`, `versionName "0.1.0"`, JVM 타깃 17
- `androidApp/src/main/AndroidManifest.xml`: `MainActivity` 런처, 라벨 `@string/app_name`, 아이콘은 Android 기본 아이콘(`@android:drawable/sym_def_app_icon`). 앱 아이콘은 출시 준비에서 만든다. `INTERNET` 권한은 아직 넣지 않는다.
- `androidApp/src/main/res/values/strings.xml`: `app_name` = 루틴핏
- `androidApp/src/main/kotlin/com/routinefit/app/MainActivity.kt`: `enableEdgeToEdge()` + `setContent { App() }`
- `iosApp/`: JetBrains KMP-App-Template의 Xcode 프로젝트를 가져와 바꾼다
  - `Configuration/Config.xcconfig`: `TEAM_ID=`(비움), `BUNDLE_ID=com.routinefit.app`, `APP_NAME=루틴핏`
  - `project.pbxproj`: `IPHONEOS_DEPLOYMENT_TARGET = 17.0`, `PRODUCT_BUNDLE_IDENTIFIER = "${BUNDLE_ID}"`(템플릿의 `${TEAM_ID}` 접미어 제거), "Compile Kotlin Framework" 단계는 `cd "$SRCROOT/.."` 후 `./gradlew :shared:embedAndSignAppleFrameworkForXcode` 유지
  - `iosApp/iOSApp.swift`(Koin 초기화 제거), `ContentView.swift`(`MainViewControllerKt.MainViewController()`), `Info.plist`(`UIRequiredDeviceCapabilities`의 armv7 제거, 세로 고정), `Assets.xcassets`(아이콘 Contents.json만, 이미지 없음)
  - `local.properties`는 커밋하지 않는다. Linux에서는 `sdk.dir` 대신 `ANDROID_HOME`을 쓴다

**DoD**: AC3, AC4, AC5, AC6
**검증**: `ANDROID_HOME=$HOME/Android/Sdk ./app/gradlew -p app :androidApp:assembleDebug`, 그다음 `aapt2 dump badging` (AC4)

## Task 4. 전체 검증과 증거 (컨트롤러)

1. AC1: `./server/gradlew -p server build`
2. AC2: `bootRun` 백그라운드 → `curl -s localhost:8080/actuator/health` → 종료, compose 컨테이너 정리
3. AC3·AC4: `./app/gradlew -p app :androidApp:assembleDebug`, `aapt2 dump badging …`
4. AC7: `git status --porcelain`
5. R1: `git diff --stat dev -- docs/0*.md docs/research`
6. AC5·AC6: 맥북에서 할 명령을 완료 보고와 PR 본문에 적는다
