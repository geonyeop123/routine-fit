# 저장소 운영 규칙(기획 저장소 #8) — plan

- 설계: [design.md](design.md), 완료 기준: [dod.md](dod.md) (FROZEN 2026-12-06)
- 경로는 저장소 루트 기준이다. `PUB`=`geonyeop123/routine-fit`(새 public), `PRI`=`geonyeop123/routine-fit-planning`(지금 저장소 이름 변경).
- ⚠ 표시 태스크는 GitHub에 외부 변경을 만든다. 컨트롤러가 직접 실행한다.

## Task 1. public에 들어갈 파일 변경 (worktree, 서브에이전트)

**파일**
- `.gitignore`에 추가: `planning/`, `.env`, `.env.*`(단 `!.env.example`), `*.jks`, `*.keystore`, `keystore.properties`, `*.p8`, `*.p12`, `*.mobileprovision`, `google-services.json`, `GoogleService-Info.plist`, `app/iosApp/Configuration/Config.local.xcconfig`. 섹션 주석으로 "비밀값"을 구분한다.
- `scripts/check-ignored-secrets.sh` (신규, 실행 비트): DoD AC8의 표본 경로 11개를 `git check-ignore -q --no-index`로 검사한다. 무시되지 않는 경로를 한 줄씩 출력하고, 하나라도 있으면 exit 1, 전부 무시되면 exit 0. `set -euo pipefail`, 저장소 루트 기준으로 동작한다(`git rev-parse --show-toplevel`).
  - 증명: 정상 실행 exit 0. `.gitignore`에서 `.env` 줄을 임시로 지운 사본으로 실행하면 exit 1과 `.env` 출력. 사본은 `git -c core.excludesFile=` 대신 임시 디렉터리의 git 저장소에서 재현한다. 원본 `.gitignore`는 건드리지 않는다.
- `app/iosApp/Configuration/Config.xcconfig`: `TEAM_ID=` 기본값을 유지하고 파일 끝에 `#include? "Config.local.xcconfig"`를 넣는다(뒤에 정의한 값이 이긴다). `app/iosApp/Configuration/Config.local.xcconfig.example`(신규)에 `TEAM_ID=YOUR_TEAM_ID` 한 줄과 주석.
- `.github/pull_request_template.md`: `Closes #` / `## 개발자 이해문서` / `## 왜` / `## 변경 내용` / `## 테스트 계획`(체크박스) — 지금까지 PR 본문 형식.
- `.github/ISSUE_TEMPLATE/feature.md`(name·about·labels 프런트매터, `## 목적` `## 할 일` `## 참고`), `bug.md`(`## 증상` `## 재현` `## 기대 동작` `## 환경`), `config.yml`(`blank_issues_enabled: true`).
- `CONTRIBUTING.md` (신규): 4개 절 — 브랜치 전략(design.md 표), 커밋 규칙(형식·type 표), PR 규칙(squash·`Closes #N`·dev→main은 merge commit), 비밀값 관리(design.md 표 + `scripts/check-ignored-secrets.sh`). 한국어, 기존 문서 문체.
- `README.md`: public 소개로 고친다. 앱 한 줄 소개(사업 내용 없음), 디렉터리 표, 실행 명령(기존 유지), `CONTRIBUTING.md` 링크, "라이선스: 없음. 코드는 열람만 할 수 있고 복제·재배포는 허용하지 않는다." 로드맵 링크(`docs/03-…`)는 지운다.
- `docs/05-architecture.md`: `03-mvp-roadmap.md`·`04-feature-spec.md`로 가는 마크다운 링크를 텍스트로 바꾼다("MVP 범위 및 로드맵(기획 저장소)"). 이슈 번호 `#1`~`#5`는 "기획 #N"으로 바꾼다. 문서 내용은 바꾸지 않는다. `research/` 링크도 같은 방식.
- `docs/work/issue-6-project-setup/*.md`: 옛 저장소의 이슈·PR 링크와 `#5`·`#6` 언급을 "기획 저장소 #6"처럼 바꾼다. 이해문서의 커밋 고정 링크는 public에 없는 커밋이라 지우고 "기획 저장소 PR #26"으로 적는다.
- 줄바꿈: `git add --renormalize .` 후 `app/gradlew.bat`·`server/gradlew.bat`이 index에서 LF인지 확인(`git ls-files --eol`).

**DoD**: AC6, AC8, AC9, AC10
**검증**: `bash scripts/check-ignored-secrets.sh`, 위반 표본 증명, `git ls-files --eol '*.bat'`, `git grep -nE '\]\((\.\./)*(0[1-4]-[a-z-]+\.md|research/)' -- docs` 0건, 새 worktree에서 `git status --porcelain` 비어 있음, `./server/gradlew -p server build`(R1), `./app/gradlew -p app :androidApp:assembleDebug`(R2)

## Task 2. ⚠ 저장소 이름 변경과 public 생성 (컨트롤러)

1. `gh repo rename routine-fit-planning -R geonyeop123/routine-fit --yes`. 로컬 remote URL을 새 이름으로 바꾼다.
2. 초기 커밋을 만든다: Task 1 HEAD 트리에서 `docs/01-*`, `docs/02-*`, `docs/03-*`, `docs/04-*`, `docs/research/`를 뺀 트리. 임시 index(`GIT_INDEX_FILE`)로 `read-tree HEAD` → `rm --cached -r` → `write-tree` → `commit-tree`(부모 없음). 메시지 `chore: 루틴핏 저장소 공개 시작` + 불릿.
3. `gh repo create geonyeop123/routine-fit --public --description "<한 줄>"`. 초기 커밋을 `dev`와 `main`에 push. 기본 브랜치 `dev`.
4. 새 클론에서 AC2·AC9·AC10을 검사한다.

## Task 3. ⚠ public 설정과 이슈 (컨트롤러)

- `gh repo edit`: `--enable-squash-merge --enable-merge-commit --enable-rebase-merge=false --delete-branch-on-merge`, 기본 브랜치 `dev`.
- `gh api -X PATCH repos/PUB` security_and_analysis: `secret_scanning`·`secret_scanning_push_protection` enabled.
- ruleset `dev-main 보호`: target branch, include `refs/heads/dev`·`refs/heads/main`, rules `deletion`, `non_fast_forward`, `pull_request`(required_approving_review_count 0, 허용 머지 방식 squash·merge), enforcement active, bypass 없음.
- 라벨: `mvp`(설명에서 `docs/03…` 경로 제거), `server`, `android`, `ios`, `web`, `축소 불가`, `축소 1~3순위`. `external`은 만들지 않는다.
- 마일스톤 M0~M3: 제목·마감일 그대로, 설명의 `#4~#8`은 "기획 저장소 #4~#8"로.
- 이슈 12개: PRI #7, #12~#22를 번호 순서로 다시 만든다. 제목·라벨·마일스톤 유지. 본문에서 `docs/0[1-4]-…`·`docs/research/…` 경로는 "기능 명세(비공개)" 식으로, `#N` 참조는 PUB 새 번호가 있으면 그것으로, 없으면 "기획 #N"으로 바꾼다. 원본 번호 → 새 번호 표를 남긴다. #7 본문 끝에 PRI #7의 논의 메모(댓글)를 옮긴다.
- PRI 원본 12개: "public 저장소로 옮김: geonyeop123/routine-fit#M" 댓글 후 닫는다(reason: not planned 아님, completed 아님 → `--reason "not planned"`는 쓰지 않고 기본 닫기).

**DoD**: AC1, AC4, AC5, AC7

## Task 4. private 정리 (컨트롤러 + PR)

- PRI에 브랜치 `chore/issue-8-split-planning`: `app/`, `server/`, `web/`, `docs/05-architecture.md`, `docs/work/`, `.gitattributes` 삭제. `README.md`를 기획 저장소 소개로(코드는 PUB 링크). `.gitignore`는 `.dashboard/`·`.superpowers/`·`.idea/`·`.DS_Store`만 남긴다.
- PR 만들고 squash 머지. 기획 저장소 #8은 PUB 초기 커밋 링크를 남기고 이 PR로 닫는다.

**DoD**: AC3

## Task 5. 로컬 재구성 (컨트롤러)

- `~/IdeaProjects/routine-fit` → `~/IdeaProjects/routine-fit-old`(worktree 포함 그대로).
- `git clone PUB ~/IdeaProjects/routine-fit`, `git clone PRI ~/IdeaProjects/routine-fit/planning`.
- `.dashboard/`를 새 폴더로 복사하고 `.git/info/exclude`에 `.dashboard/`, `.superpowers/`, `.worktrees/` 추가. `build_data.py`가 milestones·mvp 이슈는 PUB에서, 기획 저장소 #23은 PRI에서 읽게 고친다.
- `~/IdeaProjects/routine-fit-old` 삭제는 사용자 확인 뒤.
- 메모리(`mvp-status-dashboard`, 새 `repo-split`) 갱신.

**DoD**: AC11

## Task 6. 마무리 (컨트롤러)

- 전체 DoD 검증, 증거 로그. 이해문서(understanding.md)·run.json은 PUB에 첫 PR(`docs: #8 저장소 분리 기록`)로 올린다. 이 PR이 ruleset·템플릿이 동작하는지도 보여 준다.
