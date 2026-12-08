# 기여 가이드

이 저장소의 브랜치, 커밋, PR, 비밀값, 공개 범위, 코드 규칙을 적는다. 규칙의 원본은 이 문서다. `AGENTS.md`는 에이전트에게 빨리 알려주는 사본이라 지워도 이 문서와 검사만으로 같은 규칙이 지켜져야 한다.

## 1. 브랜치 전략

| 브랜치 | 역할 | 들어오는 방법 |
|---|---|---|
| `dev` (기본) | 통합. CI 통과 상태 유지 | 작업 브랜치의 PR을 **squash 머지** |
| `main` | 출시·배포 기준. 머지되면 서버 배포. 수동 실행으로 다른 브랜치도 배포할 수 있다 | `dev` → `main` PR을 **merge commit**으로 머지 |
| `{type}/issue-{N}-{주제}` | 작업 하나 | `dev`에서 만들고, 머지 뒤 원격에서 자동 삭제 |

`{type}`은 커밋 type과 같다. 예: `feat/issue-12-routine-crud`.

- 브랜치별 머지 방식은 ruleset으로 강제한다. `dev`는 squash만, `main`은 merge commit만 받는다. rebase 머지는 끈다. 머지된 브랜치는 자동 삭제한다.
- `dev`·`main`은 PR로만 바꾼다. 강제 push와 삭제는 막는다. 우회 권한(bypass)은 아무에게도 주지 않아 소유자도 직접 push할 수 없다. 급할 때는 ruleset을 잠시 끄고 바로 다시 켠다.
- 필요한 승인 수는 0이다. 혼자 개발하므로 작성자가 직접 머지한다. `dev`·`main`은 필수 검사 `ci-result`와 `pr-title`을 통과해야 머지된다(코드 규칙 절).

## 2. 커밋 규칙

```
{type}: {한글 제목} (#{이슈})

- 변경 내용을 불릿으로 적는다.
```

작업 브랜치의 커밋은 위 형식을 따른다. `dev`에 남는 squash 커밋은 다음처럼 만들어진다.

- 제목은 PR 제목이고, GitHub가 끝에 ` (#{PR})`를 붙인다. 그래서 PR 제목은 `{type}: {한글 제목}`까지만 쓰고 이슈 번호는 넣지 않는다. 이슈는 본문의 `Closes #N`으로 잇는다.
- 본문은 브랜치 커밋 메시지를 이어 붙인 것이다.
- `main`의 merge commit은 PR 제목과 본문을 그대로 쓴다. 출시 PR 제목은 `chore: {버전} 출시`로 쓴다.

| type | 쓰는 곳 |
|---|---|
| feat | 기능 추가 |
| fix | 버그 수정 |
| refactor | 동작이 같은 구조 변경 |
| test | 테스트만 |
| docs | 문서만 |
| chore | 빌드·설정·저장소 관리 |
| ci | CI 워크플로 |

`Co-Authored-By` 같은 꼬리말은 넣지 않는다.

## 3. PR 규칙

- 작업 브랜치에서 `dev`로 PR을 만들고 **squash 머지**한다. 제목은 `{type}: {한글 제목}`이다(이슈 번호 없이).
- 본문 첫 줄에 `Closes #N`을 적어 이슈를 닫는다.
- 이슈·PR·마일스톤에는 출시 일정(날짜)을 적지 않는다. 일정은 기획 저장소에서 관리한다.
- `.github/pull_request_template.md`의 항목(요약, 왜, 변경 내용, 테스트 계획)을 채운다.
- 출시할 때는 `dev` → `main` PR을 만들고 **merge commit**으로 머지한다.

## 4. 비밀값 관리

| 비밀값 | 어디에 두나 | 막는 방법 |
|---|---|---|
| 서버 운영 값(DB 비밀번호, JWT 키, 카카오·Apple 키) | 운영 서버의 `.env`, GitHub Actions secrets | `.env`, `.env.*`, `*.env`, `*.pem`, `*.key` 무시. `application.yaml`에는 `${ENV}` 참조만 둔다. 서버를 로컬에서 띄우려면 32바이트 이상의 `JWT_SECRET` 환경 변수가 필요하고, 짧으면 서버가 뜨지 않는다. 테스트는 `server/src/test/resources/config/application.yaml`의 테스트 전용 값을 쓴다 |
| 배포 설정(SSH 키·서버 주소) | GitHub `production` 환경: secrets `DEPLOY_HOST`, `DEPLOY_USER`, `DEPLOY_SSH_KEY`, `DEPLOY_KNOWN_HOSTS`, vars `DEPLOY_DOMAIN`, `DEPLOY_PATH`, `DEPLOY_SSH_PORT` | 값은 저장소에 두지 않는다. 설정 방법은 `deploy/README.md` |
| 약관 웹 값(운영자 이름, 연락처, 시행일, 호스팅 업체) | GitHub `github-pages` 환경 vars `LEGAL_OPERATOR_NAME`, `LEGAL_CONTACT_EMAIL`, `LEGAL_EFFECTIVE_DATE`, `LEGAL_HOSTING_PROVIDER` | html에는 `{{LEGAL_*}}` 자리표시자만 둔다. 값이 비면 `web/build.sh`가 실패한다. 설정 방법은 `web/README.md` |
| 서버 배포 값(DB 비밀번호, JWT 서명 키, R2 키) | 서버의 `deploy/.env` | `.env`는 무시한다. 템플릿은 `deploy/.env.example` |
| 로컬 개발 DB | `server/compose.yaml`의 `routinefit` 값 | 로컬 전용 값이라 커밋한다 |
| Android 서명 키 | 로컬·Actions secrets | `*.jks`, `*.keystore`, `keystore.properties` 무시 |
| iOS 팀 ID | `app/iosApp/Configuration/Config.local.xcconfig` | 이 파일은 무시하고 `Config.xcconfig`가 `#include? "Config.local.xcconfig"`로 읽는다 |
| Apple 키·프로비저닝 | 로컬·Actions secrets | `*.p8`, `*.p12`, `*.mobileprovision` 무시 |
| Firebase 등 설정 파일 | 로컬 | `google-services.json`, `GoogleService-Info.plist` 무시 |

- iOS 팀 ID는 `Config.local.xcconfig.example`을 `Config.local.xcconfig`로 복사해 채운다.
- 무시 규칙이 빠지지 않았는지 `bash scripts/check-ignored-secrets.sh`로 검사한다. 하나라도 무시되지 않으면 그 경로를 출력하고 exit 1로 끝난다.
- 저장소에서 secret scanning과 push protection을 켰다. 다만 GitHub가 막는 것은 알려진 제공자의 토큰 형식(AWS, GitHub 토큰 등)뿐이다. DB 비밀번호, JWT 키, 카카오 키 같은 값은 걸러지지 않으므로 무시 규칙과 리뷰로 막는다.
- Dependabot 취약점 알림과 비공개 취약점 신고를 켰다.

## 5. 공개 저장소

이 저장소는 공개다. 기획(아이템, 시장, BM, 로드맵, 기능 명세)과 운영 정보는 비공개 기획 저장소에 둔다. **(검사)** 는 `scripts/check-public-content.sh`가 막고, **(판단)** 은 쓰는 사람이 지킨다.

- 비공개 문서는 이름으로만 가리키고 링크하지 않는다. 예: "기획 저장소 #23", "호스팅 문서(비공개)". **(검사: 기획 저장소 링크)**
- 작업별 설계·완료 기준·계획 같은 기록 문서를 이 저장소에 만들지 않는다. PR 본문에 왜·무엇·테스트를 쓴다. **(검사: `docs/work/`)**
- 서버 운영 정보(호스트 업체, 서버 주소·계정, 운영비)를 쓰지 않는다. 코드에 필요한 것(이미지 아키텍처, 배포 절차, secret 이름)만 쓴다. 서버 주소는 Actions secrets와 서버의 `deploy/.env`에 둔다. **(검사: 공용 IP 주소. 업체·비용은 판단)**
- 일정(날짜), 사업·수익 정보, 회사·개인 정보를 쓰지 않는다. 이슈·PR·마일스톤도 같다. **(판단)**
- 이슈 본문의 편집 이력은 GitHub에 공개로 남는다. 처음부터 쓰지 않는다. **(판단)**
- 앱·서버가 수집하거나 저장하는 항목(이벤트와 그 값, 테이블 열, 외부 서비스)을 바꾸면 같은 PR에서 `web/privacy.html`을 고친다. 방침과 실제 수집이 어긋나면 스토어 심사와 법을 어긴다. **(판단)**

## 코드 규칙

규칙은 아래 다섯 자리 중 위에서부터 막을 수 있는 곳에 둔다. 에이전트를 믿을 수 있게 만드는 장치를 믿을 만한 순서로 놓은 것이다(Lauren Tan, "All Code Is Slop (Except Mine)", AI Engineer).

| 순서 | 자리 | 루틴핏에서 |
|---|---|---|
| 1 | 코드베이스: API·구조로 실수를 못 하게 | 기능별 패키지, `@Realtime`, `Clock` 주입, `deploy/` 구성 |
| 2 | 정적 분석: lint·타입·컴파일러·구조 테스트 | 아래 검사 표 |
| 3 | 검증: 테스트, 실행 증거 | 서버 테스트, 배포 스택·백업 복구 시험 |
| 4 | 문서: 판단이 필요한 것만 | 이 문서의 **(판단)** 규칙, `docs/05-architecture.md` |
| 5 | 사람 리뷰 | PR 본문(왜·무엇·테스트)과 검증 결과 |

- 같은 지적이 두 번 나오면 문서가 아니라 1~3번 자리로 옮긴다. 기존 코드를 한꺼번에 고치지 않고 새 위반부터 막는다.
- 검사의 실패 메시지에는 무엇이 틀렸는지와 고치는 방법을 함께 적는다. 문서를 읽지 않은 에이전트도 메시지만으로 고칠 수 있어야 한다.

로컬에서는 한 명령으로 돌린다. 서버 lint, 앱 lint, 스크립트 자체 테스트, 비밀값 무시 규칙, 공개 내용 검사를 모두 돌리고 결과를 요약한다. Android SDK 위치가 없으면 흔한 설치 경로를 찾아 쓴다.

```bash
bash scripts/check.sh
for t in deploy/test/*.test.sh; do bash "$t"; done   # 배포 스크립트·스택 시험(Docker 필요, deploy/를 바꿨을 때)
```

`./app/gradlew -p app lint`는 Android Lint(AGP 기본 lint 태스크)도 함께 돌린다.

테스트는 `./server/gradlew -p server test`, `./app/gradlew -p app :shared:testAndroidHostTest`로 돌린다.

| 검사 | 어디서 | 막는 것 |
|---|---|---|
| Spotless + ktlint | 서버, 앱 전 모듈 | 코드 서식 위반 |
| 컴파일 경고 | 서버, 앱(Android) | 경고가 하나라도 있으면 실패(warnings as errors). iOS 타깃은 CI의 `ios` job에서 컴파일한다 |
| ArchUnit `architectureTest` | `server/src/test/kotlin/com/routinefit/server/architecture/` | 계층 방향 `web → application → domain ← persistence`, `domain`의 Spring·JDBC·Jackson·JPA 의존, 다른 기능의 `application` 밖 접근, `config` 밖의 시스템 시간 사용(`Clock`을 주입하고 `now(clock)`만 쓴다), 필드 주입, stdout·stderr·`printStackTrace` |
| Konsist `:architecture:test` | `app/architecture/` | 아래 앱 규칙 |
| `scripts/check-public-content.sh` | 추적하는 모든 파일 | 기획 저장소 링크, `docs/work/`, 공용 IPv4 주소(5. 공개 저장소) |
| `scripts/test/run-all.sh` | `scripts/` | `check-ignored-secrets.sh`, `check-pr-title.sh`, `check-public-content.sh`의 자체 테스트 |
| `deploy/test/*.test.sh` | `deploy/` | `deploy.sh`, `check-health.sh`, 백업·복원 왕복, 전체 스택 기동(헬스·포트 비공개·비루트). ci `deploy` job이 서버 이미지 멀티 아키텍처 빌드와 함께 돌린다 |
| PR 제목 검사 | `.github/workflows/pr-title.yml` | `^(feat\|fix\|refactor\|test\|docs\|chore\|ci): [^()]+$`에 맞지 않는 제목 |

앱 규칙(Konsist)은 다음과 같다.

- `com.routinefit.rule`은 `kotlin.*`, `kotlinx.datetime.*`, `com.routinefit.rule`만 import한다.
- `rule`에는 임계값 프로퍼티를 두지 않는다. 주 생성자 프로퍼티만 허용한다.
- 날짜 계산(`kotlinx.datetime`의 plus·minus·daysUntil 등, `DatePeriod`, `DateTimePeriod`, `DateTimeUnit`)은 `rule`에서만 한다.
- `java.time`은 쓰지 않는다.
- `Clock.System`과 `currentTimeMillis`는 `com.routinefit.root`에서만 쓴다.
- `rule`의 공개 함수(override 제외)에는 `@Realtime(reason, confirmedBy)`를 붙인다. `reason`은 `WIDGET`, `NOTIFICATION`, `CHECK_FEEDBACK` 중 하나다.
- `app/architecture/realtime-rules.txt`는 `@Realtime` 목록과 같아야 한다. 다르면 실패 메시지에 새 내용이 나온다. 실시간 이유가 맞는지 확인한 뒤 반영한다.

검사로 만든 규칙에는 모두 위반 예제와, 그 예제를 잡아내는 테스트가 있다. 문서로만 있는 규칙은 **(판단)** 으로 표시한다.

CI는 `.github/workflows/ci.yml`과 `.github/workflows/pr-title.yml`이다. 약관 웹 배포는 `.github/workflows/web.yml`이 따로 맡는다(필수 검사 아님). `ci.yml`의 `changes`, `server`, `app`, `ios`, `scripts`, `public-content`, `deploy` 작업은 `ci-result` 하나로 모이고(`public-content`는 변경 감지 없이 항상 돈다), `pr-title.yml`은 `pr-title`을 낸다. 이 둘이 `dev`·`main`의 필수 검사다.

- 검사를 우회하지 않는다(억제 주석, 검사 끄기, 예외 경로 추가). 검사가 맞지 않으면 아래처럼 규칙과 검사를 고친다.
- 규칙을 더하거나 바꿀 때는 원본(이 문서나 `docs/05-architecture.md`)을 같은 PR에서 고치고, PR 본문에 이유를 적는다. `AGENTS.md`에는 에이전트가 모르면 자주 틀릴 판단만 옮긴다.
- 새 규칙은 위 다섯 자리를 위에서부터 따져 자리를 고른다. 검사를 만들기 어려우면 문서에 **(판단)** 으로 먼저 둬도 된다. 검사를 만드는 비용 때문에 규칙을 미루거나 문서 밖(PR 본문, 메모)에만 두지 않는다.
- 이미 검사가 있는 규칙을 바꾸면 검사 코드와 그 위반 예제·테스트도 같은 PR에서 고친다.
- 작업별 설계·완료 기준·계획 같은 기록은 이 저장소에 두지 않는다. PR 본문에 왜·무엇·테스트를 쓴다. 오래 갈 결정은 `docs/05-architecture.md`, 이 문서, 검사 코드에 둔다.
