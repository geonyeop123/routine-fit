---
feature: 프로젝트 구성 (app·server·web 골격)
slug: issue-6-project-setup
status: FROZEN
frozen_at: 2026-12-06
verdict_commit: 258285b
source: 기획 저장소 #6 , docs/05-architecture.md
---

## 범위

**포함**

- 루트 구조 `app/`·`server/`·`web/`·`docs/`, 루트 README에 구조와 실행 명령
- `server/`: Spring Boot 4 + Kotlin 빌드, actuator health, Flyway·Postgres 연결, 로컬 Postgres(compose), Testcontainers 테스트 1개
- `app/`: KMP `shared`·`androidApp`·`iosApp`, 공통 `App()` 화면을 두 플랫폼이 띄움, 앱 ID `com.routinefit.app`
- `web/`: 자리(README)만
- 빌드 산출물을 막는 `.gitignore`

**제외** *(명시적으로 하지 않는 것)*

- lint·formatter·CI·앱 테스트 환경(#1), 브랜치 규칙·템플릿·비밀값 관리(기획 저장소 #8)
- 테이블·API·화면 기능(#2~#12), 위젯 타깃(#6), Dockerfile·배포
- SQLDelight·Ktor·DI 등 기능 라이브러리

## 기존 gate 조사

| 찾아본 것 | 있었나 | 쓸 수 있나 |
|---|---|---|
| architecture test | 없음 (코드 없음, 2026-12-06 dev `23a6bad`) | - |
| lint 규칙 | 없음 | - (#1) |
| custom gradle/npm task | 없음. Gradle 빌드 자체가 없다 | - |
| CI job | 없음 (`.github/` 없음) | - (#1) |

## 수용기준

| # | 수용기준 (관찰 가능) | 근거 | 출처 | 티어 | 검증 수단 | 검증 명령 | 통과 조건 |
|---|---|---|---|---|---|---|---|
| AC1 | Docker가 켜진 Linux에서 서버 빌드를 돌리면 컴파일과 테스트가 성공하고, 테스트가 Postgres 17 컨테이너에 붙은 서버의 `GET /actuator/health`가 200과 `status=UP`, `components.db.status=UP`을 돌려준다고 단언한다 | 서버 골격이 DB까지 붙는지 | `요구` 기획 저장소 #6 초기 프로젝트 생성 | T1 | `신규테스트` `com.routinefit.server.HealthEndpointTest` | `./server/gradlew -p server build` | exit 0 |
| AC2 | `server/`에서 `./gradlew bootRun`만 실행하면 compose의 Postgres가 떠서 `curl localhost:8080/actuator/health`가 `{"status":"UP"...}`를 돌려준다 | 로컬 개발 명령이 하나로 된다 | `추론` | T2 | `빌드 task` `bootRun` + `server/compose.yaml` | `cd server && ./gradlew bootRun` 후 다른 터미널에서 `curl -s localhost:8080/actuator/health` | 출력에 `"status":"UP"` |
| AC3 | Android SDK가 있는 Linux에서 Android 디버그 빌드가 성공해 APK가 나온다 | Android 골격 | `요구` | T1 | `빌드 task` `:androidApp:assembleDebug` | `./app/gradlew -p app :androidApp:assembleDebug` | exit 0 |
| AC4 | AC3의 APK가 applicationId `com.routinefit.app`, minSdk 26을 가진다 | 스토어 등록 후 못 바꾸는 값 | `요구`(2026-12-06 사용자 확정) | T2 | build-tools `aapt2` | `aapt2 dump badging app/androidApp/build/outputs/apk/debug/androidApp-debug.apk` | `package: name='com.routinefit.app'`, `minSdkVersion:'26'` |
| AC5 | macOS에서 iOS 시뮬레이터용 공유 프레임워크 링크가 성공한다 | iOS 골격 | `요구` | T2 | `빌드 task` `:shared:linkDebugFrameworkIosSimulatorArm64` | `./app/gradlew -p app :shared:linkDebugFrameworkIosSimulatorArm64` (맥북) | exit 0 |
| AC6 | Xcode로 `app/iosApp`을 iOS 시뮬레이터에서 실행하고 Android 기기·에뮬레이터에서 디버그 APK를 실행하면, 두 화면 모두 `shared`의 `App()`이 그린 같은 문구("루틴핏")를 보여 준다. Xcode의 bundle ID는 `com.routinefit.app`이다 | 두 플랫폼이 같은 화면 코드를 쓴다 | `요구` | T4 | 사람 육안 | - | 사람 확인 앵커 |
| AC7 | AC1·AC3를 실행한 뒤 `git status --porcelain`의 출력이 빈 줄이다 | 빌드 산출물이 커밋에 섞이지 않는다 | `추론` | T2 | `.gitignore` | `git status --porcelain` | 출력 없음 |

**기준 개수**: 7개

**분할하지 않는 이유**: 해당 없음 (8개 이하)

**티어 강등 사유**

- AC2 → T2: `bootRun`은 끝나지 않는 프로세스라 단일 명령의 exit code로 판정할 수 없다. 같은 연결은 AC1 테스트가 T1으로 덮고, AC2는 compose 자동 기동만 본다.
- AC4 → T2: APK 내부 값을 읽는 명령이 출력 비교를 요구한다. 앱 테스트 환경은 #1 범위다.
- AC5 → T2: Kotlin/Native iOS 링크는 macOS에서만 실행된다. 이 작업 환경(WSL)에서는 실행할 수 없어 사용자가 맥북에서 재현한다.
- AC6 → T4: 시뮬레이터·기기 화면 확인이다. UI 테스트 환경은 #1 범위다.
- AC7 → T2: 출력이 비었는지가 판정 기준이라 exit code로 재지 않는다.

## 검사 산출물

해당 없음.

## 회귀 방어선

| # | 지켜야 할 동작 | 검증 명령 |
|---|---|---|
| R1 | 기존 `docs/` 문서와 상대 링크가 그대로다 | `git diff --stat dev -- docs/0*.md docs/research` (출력 없음) |

## 증거 로그

> 구현 중 append only.

### 기준선 (구현 전, 2026-12-06 `23a6bad`)

새로 만드는 골격이라 RED가 "빌드 없음"으로 나온다. assertion 실패 RED는 AC1 테스트를 먼저 쓴 뒤 남긴다.

```
$ ./server/gradlew -p server build
/bin/bash: line 195: ./server/gradlew: No such file or directory
exit=127
$ ./app/gradlew -p app :androidApp:assembleDebug
/bin/bash: line 195: ./app/gradlew: No such file or directory
exit=127
```

### AC1

```
[RED] 2026-12-06 (Task 2, actuator 의존성 넣기 전)
$ ./server/gradlew -p server test --tests '*HealthEndpointTest'
HealthEndpointTest > health reports UP with database() FAILED
    java.lang.AssertionError: Status expected:<200 OK> but was:<404 NOT_FOUND>
BUILD FAILED
(컨텍스트 기동과 Flyway의 Postgres 17 연결은 성공했다. 단언에서 실패했다.)

[GREEN] 2026-12-06 258285b (clean 후 실행)
$ ./server/gradlew -p server build
BUILD SUCCESSFUL in 15s
exit=0
test-results: tests="1" skipped="0" failures="0" errors="0"
testcase name="health reports UP with database()"
```

### AC2

```
[T2] 2026-12-06 258285b
$ cd server && ./gradlew bootRun
DockerComposeLifecycleManager : Using Docker Compose file .../server/compose.yaml
Started RoutineFitServerApplicationKt in 3.972 seconds
$ curl -s localhost:8080/actuator/health
{"components":{"db":{"status":"UP"},"diskSpace":{"status":"UP"},...},"groups":["liveness","readiness"],"status":"UP"}
```

### AC3

```
[GREEN] 2026-12-06 258285b
$ ./app/gradlew -p app :androidApp:assembleDebug   (ANDROID_HOME=~/Android/Sdk)
exit=0
```

### AC4

```
[T2] 2026-12-06 258285b
$ aapt2 dump badging app/androidApp/build/outputs/apk/debug/androidApp-debug.apk
package: name='com.routinefit.app' versionCode='1' versionName='0.1.0' ... compileSdkVersion='37'
minSdkVersion:'26'
targetSdkVersion:'37'
application-label:'루틴핏'
```

### AC5

```
[대기] Linux에서는 Kotlin/Native iOS 링크를 실행할 수 없다. 맥북에서 실행해야 한다.
(참고: Linux에서 :shared:compileKotlinIosSimulatorArm64 컴파일까지는 성공했다. 링크 태스크는 비활성화된다.)
```

### AC7

```
[T2] 2026-12-06 258285b (AC1~AC4 실행 직후)
$ git status --porcelain
(출력 없음)
```

### R1

```
2026-12-06 258285b
$ git diff --stat dev -- docs/0*.md docs/research
(출력 없음)
```

## 사람 확인 (T4)

| # | 확인 사항 | 확인자 | 날짜 | 앵커 |
|---|---|---|---|---|
| AC6 | iOS 시뮬레이터·Android에서 같은 화면, bundle ID | | | |

## 변경 요청

| 대상 | 변경 전 | 변경 후 | 사유 | 승인 |
|---|---|---|---|---|

## 최종 판정

```
DoD VERDICT: issue-6-project-setup @ 258285b
  수용기준 표:     7개  (T1 2 · T2 4 · T3 0 · T4 1)
  T1/T2 자동:      6개 중 5개 PASS, 1개(AC5) 맥북 실행 대기
  T3 기록 제출:    0개 중 0건
  T4 사람 확인:    1개 중 0건 완료, 1건 대기
  변경 요청:       0건
  => AWAITING_HUMAN
```

**사람 확인이 필요한 항목**

- AC5: 맥북에서 `./app/gradlew -p app :shared:linkDebugFrameworkIosSimulatorArm64` → exit 0
- AC6: Xcode로 `app/iosApp/iosApp.xcodeproj`를 열어 iOS 시뮬레이터에서 실행, Android 에뮬레이터·기기에서 디버그 APK 실행 → 두 화면 모두 가운데 "루틴핏". Xcode의 bundle ID `com.routinefit.app`
