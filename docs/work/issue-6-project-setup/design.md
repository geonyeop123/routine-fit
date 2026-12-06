# 프로젝트 구성(기획 저장소 #6) — 설계

- 작성일: 2026-12-06
- 관련 이슈: 기획 저장소 #6 (선행: 기획 저장소 #5 [아키텍처](../../05-architecture.md))
- 트랙: M (feature-track)

## 결정

| 항목 | 결정 | 근거 |
|---|---|---|
| 저장소 구조 | 루트에 `app/`(KMP), `server/`(Spring Boot), `web/`(약관 정적), `docs/` | 기획 저장소 #5 "다른 문서·이슈에 미치는 영향" |
| Gradle 빌드 | `app/`과 `server/`는 **서로 독립된 Gradle 빌드**(각자 wrapper·버전 카탈로그). 루트에는 Gradle을 두지 않는다 | 서버 빌드·CI가 Android SDK 없이 돈다. Kotlin·플러그인 버전을 따로 올릴 수 있다. API 형식은 공유 모듈이 아니라 JSON 계약으로 맞춘다 |
| 앱 모듈 | `app/shared`(KMP 라이브러리: 화면·규칙·DB 모두 여기), `app/androidApp`(Android 진입점), `app/iosApp`(Xcode 프로젝트) | JetBrains 공식 KMP-App-Template(2026-11)의 구조. AGP 9부터 KMP 모듈에 `com.android.application`을 같이 못 붙여서 Android 앱이 별도 모듈이 된다 |
| 앱 타깃 | Android, `iosArm64`, `iosSimulatorArm64`. 데스크톱·웹 타깃은 두지 않는다 | MVP 범위 |
| 앱 첫 화면 | `shared/commonMain`의 `App()` 컴포저블 하나를 Android `MainActivity`와 iOS `ComposeUIViewController`가 함께 띄운다 | 두 플랫폼이 같은 화면 코드를 쓰는지 확인하는 최소 골격 |
| 패키지·앱 ID | Kotlin 루트 패키지 `com.routinefit`, Android applicationId·iOS bundle ID `com.routinefit.app` (2026-12-06 사용자 확정) | 스토어에 올린 뒤에는 바꿀 수 없다 |
| Android SDK | minSdk 26, compileSdk 37.1, targetSdk 37 | 26 미만은 알림 채널·`java.time` 대응이 늘어난다. Play는 최신 targetSdk를 요구한다. compileSdk 37.1은 Compose Multiplatform 1.13.0이 쓰는 androidx compose가 요구한다(구현 중 확인) |
| iOS 이름 | 제품·실행 파일·Swift 모듈 이름은 `RoutineFit`(ASCII), 홈 화면 이름은 `CFBundleDisplayName` = 루틴핏 | 한글 제품명이 실행 파일·모듈·빌드 경로까지 번지는 것을 막는다(구현 리뷰에서 정함) |
| iOS 최소 버전 | 17.0 | 기획 저장소 #5: 위젯 버튼 체크에 iOS 17 App Intents가 필요하다 |
| 서버 | Spring Boot 4.2 + Kotlin, JDK 21 툴체인. 의존성: webmvc, actuator, jdbc, Flyway(+postgresql 모듈), PostgreSQL 드라이버, docker-compose 지원, 테스트는 Testcontainers | 기획 저장소 #5 1장. 테이블·API는 #9~#11에서 만든다 |
| 로컬 DB | `server/compose.yaml`에 Postgres 17. `spring-boot-docker-compose`가 `bootRun` 때 자동으로 띄운다 | 로컬 실행 명령을 하나로 줄인다 |
| web | `web/README.md`로 자리만 만든다. 페이지는 #12에서 만든다 | 범위 분리 |
| `.gitignore` | 빌드 산출물·IDE·OS 파일만 막는다. 비밀값 관리는 기획 저장소 #8 | 빌드 후 작업 트리가 더러워지지 않게 하는 최소한 |

## 버전 (2026-12-06 Maven Central·Google Maven 기준 최신 안정판)

Kotlin 2.5.0, Compose Multiplatform 1.13.0(material3 1.13.0), AGP 9.5.3, Gradle 9.9.3, Spring Boot 4.2.0, Testcontainers 2.0.5(Boot BOM 관리). 이 조합으로 서버 빌드와 Android 빌드가 통과했다.

Spring Boot 4에서 `TestRestTemplate`이 deprecated되어 서버 테스트는 `RestTestClient`를 쓴다.

## 범위 밖

- lint·formatter·테스트 환경·CI → #1
- 브랜치 전략·템플릿·비밀값 관리 → 기획 저장소 #8
- SQLDelight·네트워크·DI 라이브러리 → 각 기능 이슈(#2~#11)에서 필요할 때 넣는다
- 위젯 타깃(iOS Widget Extension, Glance) → #6
- Dockerfile·배포 → 배포 작업에서

## 검증 환경

이 작업은 WSL(Linux)에서 한다. 서버와 Android 빌드는 여기서 확인하고, iOS 빌드와 두 플랫폼의 실제 화면은 사용자의 맥북에서 확인한다.
