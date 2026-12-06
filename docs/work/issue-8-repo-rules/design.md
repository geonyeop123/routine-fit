# 저장소 운영 규칙(기획 저장소 #8) — 설계

- 작성일: 2026-12-06
- 관련 이슈: 기획 저장소 #8 저장소 운영 규칙 (선행: 기획 저장소 #6 프로젝트 구성)
- 트랙: M (feature-track)

## 결정 요약

저장소를 둘로 나눈다. 코드와 기술 문서는 새 public 저장소 `routine-fit`에 두고, 사업·기획 문서는 지금 저장소의 이름을 `routine-fit-planning`으로 바꿔 private으로 남긴다. **(확정, 2026-12-06)** public 저장소에서는 브랜치 전략, 커밋 규칙, PR·이슈 템플릿, 비밀값 관리 규칙을 처음부터 적용한다.

## 왜 나누나

public이 되면 Actions가 무료 무제한이 되고(macOS 러너 포함, #1의 iOS CI) 브랜치 보호(필수 체크)를 쓸 수 있다. 다만 사업·기획 문서는 공개하지 않는다. **(확정)**

지금 저장소를 그대로 public으로 바꾸고 문서만 지우는 방법은 쓸 수 없다.

- git 히스토리에 문서 커밋이 남는다.
- 히스토리를 다시 써서 강제 push해도 닫힌 PR(기획 저장소 PR #9·#10·#11·#24·#25) 페이지가 예전 커밋의 diff를 계속 보여 준다.
- 기획 저장소 이슈 #1~#5 본문도 함께 공개된다.

그래서 public 저장소는 **새 히스토리로 시작한다.**

## 무엇이 어디로 가나

| 대상 | public `routine-fit` | private `routine-fit-planning` |
|---|---|---|
| `app/`, `server/`, `web/` | O | 지운다 |
| `docs/05-architecture.md`, `docs/work/` | O | 지운다 |
| `docs/01·02·03·04`, `docs/research/` | X | O |
| git 히스토리 | 새로 시작(초기 커밋 1개) | 지금 히스토리 그대로 |
| 기존 기획 저장소 PR #9~#11·#24~#26 | 없음 | 그대로 |
| 이슈 | 개발 이슈를 새로 만든다(아래) | 기획 이슈(기획 저장소 #1~#6·#8 닫힘), 직접 할 일 기획 저장소 #23 |

**이슈.** GitHub은 private 저장소의 이슈를 public 저장소로 옮기지 못한다. 그래서 개발 이슈(기획 저장소 #7, #12~#22)와 마일스톤 M0~M3을 public 저장소에 새로 만든다. 본문은 기존 내용을 그대로 쓰되, 비공개 문서 경로(`docs/03-…`, `docs/04-…`)는 "기능 명세(비공개)"처럼 바꾼다. private 쪽의 원래 이슈는 새 이슈 링크를 남기고 닫는다. #23(직접 할 일)은 private에 남는다. **(확정)**

**public 쪽 문서의 링크.** `docs/05-architecture.md`가 `03-mvp-roadmap.md`·`04-feature-spec.md`로 거는 상대 링크는 링크를 빼고 이름만 남긴다. 이슈 번호(#3, #4…)는 "기획 저장소 #3"으로 적는다. 숫자만 남기면 public 저장소의 다른 이슈를 가리키게 된다. `docs/work/issue-6-project-setup/`의 이슈 링크도 같은 방식으로 고친다.

## 브랜치 전략

| 브랜치 | 역할 | 들어오는 방법 |
|---|---|---|
| `dev` (기본) | 통합. CI 통과 상태 유지 | 작업 브랜치의 PR을 **squash 머지** |
| `main` | 출시·배포 기준. 머지되면 서버 배포(기획 저장소 #5 9장) | `dev` → `main` PR을 **merge commit**으로 머지 |
| `{type}/issue-{N}-{주제}` | 작업 하나 | `dev`에서 만들고, 머지 뒤 원격에서 자동 삭제 |

`{type}`은 커밋 type과 같다.

- 저장소 머지 방식은 squash와 merge commit만 켜고 rebase는 끈다. 머지된 브랜치는 자동 삭제한다.
- **브랜치 보호(ruleset):** `dev`·`main`은 PR로만 바꾸고, 강제 push와 삭제를 막는다. 최종 리뷰 뒤 ruleset을 브랜치별 두 개로 나눠 `dev`는 squash만, `main`은 merge commit만 허용하게 했다. 출시 PR을 실수로 squash하면 두 브랜치 이력이 갈라지기 때문이다.
  - 혼자 개발하므로 승인 수 요구는 0으로 둔다. 자기 PR은 자기가 승인할 수 없다.
  - 필수 상태 체크는 #1에서 CI job이 생긴 뒤 이 ruleset에 더한다.

## 커밋 규칙

`{type}: {한글 제목} (#{이슈})` + 빈 줄 + `- ` 불릿 본문. squash 커밋 제목은 PR 제목에 GitHub가 ` (#PR)`을 붙인 것이다(`squash_merge_commit_title=PR_TITLE`). 그래서 PR 제목에는 이슈 번호를 넣지 않는다. `main`의 merge commit은 PR 제목·본문을 쓴다.

| type | 쓰는 곳 |
|---|---|
| feat | 기능 추가 |
| fix | 버그 수정 |
| refactor | 동작이 같은 구조 변경 |
| test | 테스트만 |
| docs | 문서만 |
| chore | 빌드·설정·저장소 관리 |
| ci | CI 워크플로 |

`Co-Authored-By` 같은 꼬리말은 넣지 않는다. 지금까지의 커밋과 같다.

## 템플릿

- `.github/pull_request_template.md`: `Closes #`, 개발자 이해문서 링크, 왜, 변경 요약, 테스트 계획. 지금까지 PR 본문 형식과 같다.
- `.github/ISSUE_TEMPLATE/`: `feature.md`(목적·할 일·참고), `bug.md`(증상·재현·기대·환경), `config.yml`(빈 이슈 허용). 기존 이슈 본문 형식(목적 / 할 일 / 참고)을 따른다.

## 비밀값 관리

| 비밀값 | 어디에 두나 | 막는 방법 |
|---|---|---|
| 서버 운영 값(DB 비밀번호, JWT 키, 카카오·Apple 키) | 운영 서버의 `.env`, GitHub Actions secrets | `.env`, `.env.*` 무시. `application.yaml`에는 `${ENV}` 참조만 둔다 |
| 로컬 개발 DB | `server/compose.yaml`의 `routinefit` 값 | 로컬 전용 값이라 커밋한다 |
| Android 서명 키 | 로컬·Actions secrets | `*.jks`, `*.keystore`, `keystore.properties` 무시 |
| iOS 팀 ID | `app/iosApp/Configuration/Config.local.xcconfig` | 이 파일은 무시하고 `Config.xcconfig`가 `#include? "Config.local.xcconfig"`로 읽는다 |
| Apple 키·프로비저닝 | 로컬·Actions secrets | `*.p8`, `*.p12`, `*.mobileprovision` 무시 |
| Firebase 등 설정 파일 | 로컬 | `google-services.json`, `GoogleService-Info.plist` 무시 |

- **GitHub 설정:** public 저장소에서 secret scanning과 push protection을 켠다. GitHub가 막는 것은 알려진 제공자의 토큰 형식뿐이라 DB 비밀번호·JWT 키 같은 값은 무시 규칙과 리뷰로 막는다. Dependabot 알림과 비공개 취약점 신고도 켠다.
- **문서화:** 이 규칙들은 `CONTRIBUTING.md`에 적는다.

## 정리할 문제

`.gitattributes`의 `*.bat text eol=crlf`에 맞지 않게 `gradlew.bat`이 CRLF로 커밋되어 있다. 그래서 새로 체크아웃하면 "수정됨"으로 보인다. `git add --renormalize .`로 고친다(기획 저장소 #6에서 들어온 문제).

## 로컬 작업 구조

```
~/IdeaProjects/routine-fit/          ← public 저장소 클론 (Claude 작업 경로 그대로)
├── app/ server/ web/ docs/
└── planning/                        ← private 저장소 클론 (public의 .gitignore가 무시)
    └── docs/01~04, research/
```

Claude는 한 폴더에서 두 저장소를 함께 본다. 커밋과 PR은 디렉터리마다 각자의 저장소로 간다. 지금의 로컬 폴더는 `routine-fit-old`로 이름을 바꿔 두고, 새로 클론한 것이 확인되면 사용자 확인 뒤 지운다. `.dashboard/`(현황판 스크립트)와 `.claude/`는 새 폴더로 옮긴다. 현황판 스크립트는 이슈를 두 저장소에서 읽도록 고친다(저장소 밖 로컬 도구).

## 실행 순서 (되돌리기 어려운 것 표시 ⚠)

1. 이 worktree에서 public에 들어갈 변경을 커밋한다(템플릿, `CONTRIBUTING.md`, `.gitignore`, xcconfig, 링크 정리, renormalize, README).
2. ⚠ GitHub에서 지금 저장소의 이름을 `routine-fit-planning`으로 바꾼다. 옛 URL은 새 저장소를 만들기 전까지 리다이렉트된다.
3. ⚠ public 저장소 `routine-fit`을 만든다. 1의 트리에서 비공개 문서를 뺀 내용을 초기 커밋 하나로 push한다(`dev`, `main`, 기본 브랜치 `dev`).
4. ⚠ public 저장소 설정: 머지 방식, 자동 삭제, ruleset, secret scanning·push protection, 라벨, 마일스톤, 이슈 재생성.
5. private 저장소: PR로 코드·공개 문서를 지우고, 이슈 정리(새 링크 남기고 닫기).
6. 로컬 폴더 재구성, 현황판 스크립트·메모리 갱신.

## 범위 밖

- CI 워크플로와 필수 체크 지정 → #1
- 배포 워크플로(`main` 머지 → 서버 배포) → 배포 작업

## 계약 승인에서 정한 것 (2026-12-06)

- **라이선스:** 두지 않는다(모든 권리 보유). README에 "라이선스 없음 — 코드는 열람만 가능하다"를 한 줄 적는다. **(확정)**
- **개발 이슈 위치:** public에 새로 만든다. **(확정)**
