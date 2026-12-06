# 기여 가이드

이 저장소의 브랜치, 커밋, PR, 비밀값 규칙을 적는다.

## 1. 브랜치 전략

| 브랜치 | 역할 | 들어오는 방법 |
|---|---|---|
| `dev` (기본) | 통합. CI 통과 상태 유지(CI는 #1 이후) | 작업 브랜치의 PR을 **squash 머지** |
| `main` | 출시·배포 기준. 머지되면 서버 배포(배포 작업 이후) | `dev` → `main` PR을 **merge commit**으로 머지 |
| `{type}/issue-{N}-{주제}` | 작업 하나 | `dev`에서 만들고, 머지 뒤 원격에서 자동 삭제 |

`{type}`은 커밋 type과 같다. 예: `feat/issue-12-routine-crud`.

- 브랜치별 머지 방식은 ruleset으로 강제한다. `dev`는 squash만, `main`은 merge commit만 받는다. rebase 머지는 끈다. 머지된 브랜치는 자동 삭제한다.
- `dev`·`main`은 PR로만 바꾼다. 강제 push와 삭제는 막는다. 우회 권한(bypass)은 아무에게도 주지 않아 소유자도 직접 push할 수 없다. 급할 때는 ruleset을 잠시 끄고 바로 다시 켠다.
- 필요한 승인 수는 0이다. 혼자 개발하므로 작성자가 직접 머지한다. CI 필수 검사는 #1에서 이 ruleset에 더한다.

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
- `.github/pull_request_template.md`의 항목(개발자 이해문서, 왜, 변경 내용, 테스트 계획)을 채운다.
- 출시할 때는 `dev` → `main` PR을 만들고 **merge commit**으로 머지한다.

## 4. 비밀값 관리

| 비밀값 | 어디에 두나 | 막는 방법 |
|---|---|---|
| 서버 운영 값(DB 비밀번호, JWT 키, 카카오·Apple 키) | 운영 서버의 `.env`, GitHub Actions secrets | `.env`, `.env.*`, `*.env`, `*.pem`, `*.key` 무시. `application.yaml`에는 `${ENV}` 참조만 둔다 |
| 로컬 개발 DB | `server/compose.yaml`의 `routinefit` 값 | 로컬 전용 값이라 커밋한다 |
| Android 서명 키 | 로컬·Actions secrets | `*.jks`, `*.keystore`, `keystore.properties` 무시 |
| iOS 팀 ID | `app/iosApp/Configuration/Config.local.xcconfig` | 이 파일은 무시하고 `Config.xcconfig`가 `#include? "Config.local.xcconfig"`로 읽는다 |
| Apple 키·프로비저닝 | 로컬·Actions secrets | `*.p8`, `*.p12`, `*.mobileprovision` 무시 |
| Firebase 등 설정 파일 | 로컬 | `google-services.json`, `GoogleService-Info.plist` 무시 |

- iOS 팀 ID는 `Config.local.xcconfig.example`을 `Config.local.xcconfig`로 복사해 채운다.
- 무시 규칙이 빠지지 않았는지 `bash scripts/check-ignored-secrets.sh`로 검사한다. 하나라도 무시되지 않으면 그 경로를 출력하고 exit 1로 끝난다.
- 저장소에서 secret scanning과 push protection을 켰다. 다만 GitHub가 막는 것은 알려진 제공자의 토큰 형식(AWS, GitHub 토큰 등)뿐이다. DB 비밀번호, JWT 키, 카카오 키 같은 값은 걸러지지 않으므로 무시 규칙과 리뷰로 막는다.
- Dependabot 취약점 알림과 비공개 취약점 신고를 켰다.
