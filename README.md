# routine-fit

루틴핏은 나에게 맞는 루틴을 만들고 꾸준히 이어 가도록 돕는 모바일 앱이다. 모바일 앱, 서버, 웹, 문서를 한 저장소에서 관리한다.

## 디렉터리 구조

| 경로 | 내용 |
| --- | --- |
| `app/` | Kotlin Multiplatform + Compose Multiplatform 모바일 앱 (`shared`, `androidApp`, `iosApp`) |
| `server/` | Spring Boot 4 + Kotlin 서버 (JDK 21, PostgreSQL) |
| `web/` | 개인정보처리방침·이용약관 등 정적 페이지 |
| `docs/` | 아키텍처 문서와 작업별 설계·기록(`docs/work/`) |

`app/`과 `server/`는 서로 독립된 Gradle 빌드이며 각자 Gradle Wrapper를 가진다.

## 필요한 도구

- JDK 21
- Docker (서버 실행과 테스트에 필요)
- Android SDK (Android 빌드에 필요)
- macOS와 Xcode (iOS 빌드에 필요)

## 실행 방법

### 서버

```bash
cd server
./gradlew bootRun   # Docker가 떠 있어야 한다. compose의 PostgreSQL 17이 자동으로 뜬다.
./gradlew build     # 테스트는 Testcontainers로 PostgreSQL을 띄운다.
```

### Android

```bash
cd app
./gradlew :androidApp:assembleDebug
```

Android 빌드에는 SDK 플랫폼 `android-37.1`이 필요하다 (compileSdk 37.1).

Android SDK 경로는 `ANDROID_HOME` 환경 변수나 `app/local.properties`의 `sdk.dir`로 지정한다.

### iOS

macOS에서 Xcode로 `app/iosApp/iosApp.xcodeproj`를 열고 실행한다. 빌드 단계에서 `./gradlew :shared:embedAndSignAppleFrameworkForXcode`가 자동으로 호출된다.

실제 iPhone에서 실행하려면 `app/iosApp/Configuration/Config.local.xcconfig.example`을 같은 폴더의 `Config.local.xcconfig`로 복사하고 `TEAM_ID`에 Apple 개발자 팀 ID를 넣는다. `Config.local.xcconfig`는 git이 무시하므로 개인 팀 ID가 커밋되지 않는다.

## 문서

- [아키텍처](docs/05-architecture.md)
- [기여 가이드](CONTRIBUTING.md): 브랜치, 커밋, PR, 비밀값 규칙

## 라이선스

없음. 코드는 열람만 할 수 있고 복제·재배포는 허용하지 않는다.
