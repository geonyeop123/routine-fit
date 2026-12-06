# 개발자 이해문서 — 루틴핏 프로젝트 구성 (app·server·web 골격)

- PR: 기획 저장소 PR #26
- 브랜치: chore/issue-6-project-setup ← dev
- 작성: 2026-12-06 · 문맥: warm

## 1. TL;DR

저장소 하나에 `app/`(Kotlin Multiplatform 앱), `server/`(Spring Boot 서버), `web/`(약관 페이지 자리)를 만들었다.
서버는 Postgres 17에 붙어 `/actuator/health`가 UP을 돌려주고, Android 앱은 "루틴핏" 한 줄짜리 화면으로 빌드된다.
iOS 프로젝트도 들어 있지만 Linux에서 작업해 아직 빌드하지 않았다. 맥북에서 확인해야 한다.

## 2. 왜

기획 저장소 #5 아키텍처에서 앱은 Kotlin Multiplatform + Compose Multiplatform, 서버는 Spring Boot + Kotlin + Postgres로 정했다. 기능 개발(#2~#12)을 바로 시작하려면 두 빌드가 지금 돌아가야 한다.

이 PR은 기능을 넣지 않는다. 각 기능 이슈가 의존성을 필요할 때 넣도록, 빌드가 돌고 두 플랫폼이 같은 화면 코드를 쓰는 데까지만 만든다. lint·CI는 #1, 브랜치 규칙·비밀값 관리는 기획 저장소 #8이 맡는다.

## 3. 무엇을 바꿨나

| 경로 | 내용 |
|---|---|
| `.gitignore`, `.gitattributes`, `README.md` | 빌드 산출물·IDE·Xcode 사용자 파일 제외, `gradlew` LF 고정, 구조와 실행 명령 |
| `server/` | Spring Boot 4.2 + Kotlin 2.5, JDK 21 툴체인. webmvc·actuator·jdbc·Flyway·Postgres 드라이버, `compose.yaml`(Postgres 17) |
| `server/src/test/.../HealthEndpointTest.kt` | Testcontainers Postgres 17에 붙은 서버의 `GET /actuator/health`가 200, `status=UP`, `components.db.status=UP`인지 확인 |
| `app/shared` | KMP 라이브러리. `commonMain/App.kt`의 `App()`이 유일한 화면, `iosMain/MainViewController.kt`가 iOS에 넘긴다 |
| `app/androidApp` | `MainActivity`가 `App()`을 띄운다. applicationId `com.routinefit.app`, minSdk 26, compileSdk 37.1, targetSdk 37 |
| `app/iosApp` | JetBrains KMP-App-Template의 Xcode 프로젝트를 고친 것. bundle ID `com.routinefit.app`, iOS 17.0, 홈 화면 이름 루틴핏 |
| `web/README.md` | #12에서 약관 페이지를 만든다는 안내 |
| `docs/work/issue-6-project-setup/` | design·plan·dod(FROZEN, 증거 로그)와 이 문서 |

## 4. 설계

```mermaid
flowchart LR
  subgraph app["app/ (Gradle 빌드 1)"]
    shared["shared<br/>commonMain: App()<br/>iosMain: MainViewController()"]
    android["androidApp<br/>MainActivity"]
    ios["iosApp (Xcode)<br/>ContentView.swift"]
    android -->|implementation| shared
    ios -->|"Shared.framework<br/>(embedAndSignAppleFrameworkForXcode)"| shared
  end
  subgraph server["server/ (Gradle 빌드 2)"]
    boot["Spring Boot<br/>actuator · Flyway"]
    pg[("Postgres 17<br/>bootRun: compose.yaml<br/>test: Testcontainers")]
    boot --> pg
  end
  app -. "HTTPS JSON (#9~#11)" .-> server
```

두 빌드는 서로를 참조하지 않는다. 앱과 서버 사이의 계약은 공유 모듈이 아니라 JSON API로 맞춘다.

## 5. 주요 결정과 버린 대안

- **app과 server를 독립 Gradle 빌드로 나눴다.** 루트 하나에 묶으면 서버 빌드와 서버 CI에도 Android SDK가 필요하고, Kotlin·플러그인 버전을 같이 올려야 한다. 버린 대안은 루트 멀티 프로젝트와 API DTO 공유 모듈이다. 대가는 wrapper가 두 벌 있고 API 형식을 양쪽에서 따로 맞춰야 한다는 점이다.
- **앱 모듈은 `shared` + `androidApp` + `iosApp`이다.** AGP 9부터는 KMP 모듈에 `com.android.application`을 같이 붙일 수 없다. 그래서 공식 템플릿(Kotlin/KMP-App-Template, 2026-11)처럼 Android 앱을 별도 모듈로 뒀다. 예전 템플릿의 `composeApp` 단일 모듈 구조는 버렸다.
- **Compose Multiplatform 1.13.0에 compileSdk 37.1.** 1.13.0이 쓰는 androidx compose가 compileSdk 37.1을 요구해 `checkDebugAarMetadata`에서 실패했다. 구현자는 처음에 CMP 1.12.2와 material3 `1.12.0-alpha03`으로 낮췄다. alpha 의존성을 피하려고 platform 37.1을 설치하고 1.13.0과 material3 1.13.0(안정판)으로 되돌렸다. compileSdk의 major와 minor 값은 버전 카탈로그 한 곳에서 읽는다.
- **iOS 제품 이름은 `RoutineFit`, 홈 화면 이름은 `CFBundleDisplayName=루틴핏`이다.** 처음에는 `APP_NAME=루틴핏`이었다. 그러면 실행 파일, Swift 모듈 이름, `.app` 경로, dSYM까지 한글이 된다. 이것을 맥에서 시험해 볼 수 없어 ASCII로 바꿨다.
- **Android에 `Theme.Material.Light.NoActionBar`를 적용했다.** 테마가 없으면 기본 테마의 액션 바가 "루틴핏" 제목을 위에 그린다. 그러면 iOS와 화면이 달라진다.
- **서버 테스트는 `RestTestClient`로 쓴다.** Spring Boot 4에서 `TestRestTemplate`은 deprecated이고, 별도 모듈이 없으면 테스트가 기동 단계에서 실패했다.
- **`spring-boot-docker-compose`는 `developmentOnly`로 넣었다.** `bootRun`할 때만 compose를 띄우고 테스트 클래스패스에는 없다. 테스트는 Testcontainers만 쓴다.
- **compose 포트는 `5432:5432`로 고정했다.** psql이나 IDE에서 알려진 포트로 붙을 수 있다. 다른 Postgres가 5432를 쓰고 있으면 충돌한다.

## 6. 동작 확인 방법

Linux(WSL)에서 확인한 것 (기획 저장소 PR #26, 증거는 [dod.md](dod.md)의 증거 로그):

```bash
./server/gradlew -p server build                       # AC1: 테스트 1개 통과 (Docker 필요)
cd server && ./gradlew bootRun                         # AC2: compose Postgres 자동 기동
curl -s localhost:8080/actuator/health                 #      → "status":"UP", db UP
ANDROID_HOME=~/Android/Sdk ./app/gradlew -p app :androidApp:assembleDebug   # AC3
aapt2 dump badging app/androidApp/build/outputs/apk/debug/androidApp-debug.apk  # AC4: com.routinefit.app, minSdk 26
git status --porcelain                                 # AC7: 출력 없음
```

맥북에서 확인할 것 (DoD AWAITING_HUMAN):

```bash
./app/gradlew -p app :shared:linkDebugFrameworkIosSimulatorArm64   # AC5
open app/iosApp/iosApp.xcodeproj    # AC6: 시뮬레이터에서 "루틴핏" 화면, bundle ID com.routinefit.app
```

Android도 에뮬레이터나 기기에서 같은 화면이 뜨는지 본다(AC6).

## 7. 후속·리스크·함정

- **iOS는 아직 한 번도 빌드하지 않았다.** pbxproj는 템플릿에서 세 가지만 바꿨다. 제품 이름, 배포 대상 17.0, `${TEAM_ID}` 접미어 제거다. 객체 ID와 참조는 리뷰에서 스크립트로 맞춰 봤다. 그래도 링크, 프레임워크 검색 경로, 서명 문제는 맥에서 처음 드러난다.
- **실기기에서 실행하려면 `Config.xcconfig`의 `TEAM_ID`를 채워야 한다.** 이 파일은 커밋되므로 개인 팀 ID가 커밋에 섞이지 않게 주의한다. (기획 저장소 #8 이후로는 무시되는 `Config.local.xcconfig`에 넣는다.) 비밀값 관리 방식은 기획 저장소 #8에서 정한다.
- **Android 빌드에는 SDK 플랫폼 `android-37.1`이 필요하다.** 37.0만 깔린 환경에서는 `checkDebugAarMetadata`에서 실패한다.
- **`/actuator/health`가 DB 상태를 인증 없이 보여 준다**(`show-components: always`). 인증을 붙이는 #9에서 `when-authorized`로 바꾼다.
- **iPad는 모든 방향을 허용한다.** iPad 멀티태스킹이 요구한다. iPhone은 세로 고정이다. 출시 준비 때 iPad 지원 여부와 함께 다시 본다.
- **앱 아이콘이 없다.** Android는 시스템 기본 아이콘을 쓰고, iOS AppIcon은 비어 있어 actool이 경고한다. 출시 준비에서 만든다.
- **앱 쪽 테스트 소스셋은 없다.** 테스트 환경은 #1에서 구성한다.
