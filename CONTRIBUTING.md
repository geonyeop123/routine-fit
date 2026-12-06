# 기여 가이드

이 저장소의 브랜치, 커밋, PR, 비밀값 규칙을 적는다.

## 1. 브랜치 전략

| 브랜치 | 역할 | 들어오는 방법 |
|---|---|---|
| `dev` (기본) | 통합. CI 통과 상태 유지 | 작업 브랜치의 PR을 **squash 머지** |
| `main` | 출시·배포 기준. 머지되면 서버 배포 | `dev` → `main` PR을 **merge commit**으로 머지 |
| `{type}/issue-{N}-{주제}` | 작업 하나 | `dev`에서 만들고, 머지 뒤 원격에서 자동 삭제 |

`{type}`은 커밋 type과 같다. 예: `feat/issue-12-routine-crud`.

- 저장소 머지 방식은 squash와 merge commit만 켜고 rebase는 끈다. 머지된 브랜치는 자동 삭제한다.
- `dev`·`main`은 PR로만 바꾼다. 강제 push와 삭제는 막는다.

## 2. 커밋 규칙

```
{type}: {한글 제목} (#{이슈})

- 변경 내용을 불릿으로 적는다.
```

squash 머지 커밋도 같은 형식이다. PR 제목이 곧 커밋 제목이다.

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

- 작업 브랜치에서 `dev`로 PR을 만들고 **squash 머지**한다.
- 본문 첫 줄에 `Closes #N`을 적어 이슈를 닫는다.
- `.github/pull_request_template.md`의 항목(개발자 이해문서, 왜, 변경 내용, 테스트 계획)을 채운다.
- 출시할 때는 `dev` → `main` PR을 만들고 **merge commit**으로 머지한다.

## 4. 비밀값 관리

| 비밀값 | 어디에 두나 | 막는 방법 |
|---|---|---|
| 서버 운영 값(DB 비밀번호, JWT 키, 카카오·Apple 키) | 운영 서버의 `.env`, GitHub Actions secrets | `.env`, `.env.*` 무시. `application.yaml`에는 `${ENV}` 참조만 둔다 |
| 로컬 개발 DB | `server/compose.yaml`의 `routinefit` 값 | 로컬 전용 값이라 커밋한다 |
| Android 서명 키 | 로컬·Actions secrets | `*.jks`, `*.keystore`, `keystore.properties` 무시 |
| iOS 팀 ID | `app/iosApp/Configuration/Config.local.xcconfig` | 이 파일은 무시하고 `Config.xcconfig`가 `#include? "Config.local.xcconfig"`로 읽는다 |
| Apple 키·프로비저닝 | 로컬·Actions secrets | `*.p8`, `*.p12`, `*.mobileprovision` 무시 |
| Firebase 등 설정 파일 | 로컬 | `google-services.json`, `GoogleService-Info.plist` 무시 |

- iOS 팀 ID는 `Config.local.xcconfig.example`을 `Config.local.xcconfig`로 복사해 채운다.
- 무시 규칙이 빠지지 않았는지 `bash scripts/check-ignored-secrets.sh`로 검사한다. 하나라도 무시되지 않으면 그 경로를 출력하고 exit 1로 끝난다.
- 저장소에서 secret scanning과 push protection을 켠다. 비밀값이 섞인 push는 GitHub가 거부한다.
