# 저장소 분리와 운영 규칙 — 개발자 이해문서

> 기획 저장소 #8 · 기획 저장소 PR #27(정리) · 이 저장소의 첫 PR(기록) · 2026-12-06 · warm

## 1. TL;DR

- 저장소를 둘로 나눴다. 코드와 기술 문서는 이 public 저장소(`routine-fit`), 기획 문서는 private 저장소(`routine-fit-planning`)에 둔다.
- 이 저장소는 히스토리를 새로 시작했다. 초기 커밋 `4bc9182` 하나에 기획 문서가 들어간 적이 없다. 개발 이슈 12개는 #1~#12로 다시 만들었다.
- 브랜치·커밋·PR·비밀값 규칙을 `CONTRIBUTING.md`에 적고 GitHub 설정(ruleset, 머지 방식, secret scanning)으로 강제한다.

## 2. 왜

- **문제:** 코드는 공개하고 싶지만 기획 문서(아이템, 시장, 로드맵, 기능 명세)는 공개하고 싶지 않았다. 한 저장소에서는 둘을 나눠 공개할 수 없다.
- **public이 필요한 이유:** 무료 플랜의 private 저장소에서는 ruleset·브랜치 보호를 쓸 수 없고(403), macOS Actions 러너는 분당 10배로 계산된다. public이면 둘 다 풀린다. 다음 작업(#1 CI)이 macOS에서 iOS를 빌드해야 한다.
- **제약:**
  - private 이슈는 public 저장소로 옮길(transfer) 수 없다. 그래서 다시 만들었다.
  - 저장소를 public으로 바꾸기만 하면 옛 커밋과 닫힌 PR의 diff로 기획 문서가 그대로 보인다. 그래서 히스토리를 새로 시작했다.

## 3. 무엇을 바꿨나

| 대상 | 변경 |
|---|---|
| GitHub | 옛 저장소 이름을 `routine-fit-planning`으로 바꾸고, `routine-fit`을 public으로 새로 만듦 |
| `.github/` | PR 템플릿, 이슈 템플릿(feature·bug), 빈 이슈 금지 |
| `CONTRIBUTING.md` | 브랜치 전략, 커밋 규칙, PR 규칙, 비밀값 관리 |
| `.gitignore`, `scripts/check-ignored-secrets.sh` | 비밀값 무시 규칙과 그 규칙이 빠지지 않았는지 보는 검사 |
| `app/iosApp/Configuration/` | 팀 ID를 무시되는 `Config.local.xcconfig`로 분리(`#include?`) |
| `docs/05-architecture.md`, `docs/work/` | 비공개 문서 링크를 "기획 저장소 #N"·"기능 명세(비공개) N장"으로 바꾸고 일정·사업 관련 문장을 뺌. 이슈 번호를 새 번호로 바꿈 |
| `*/gradlew.bat` | `.gitattributes`에 맞게 LF로 정규화(새 클론에서 수정됨으로 보이던 문제) |

## 4. 설계

```mermaid
flowchart LR
  subgraph PUB["routine-fit (public)"]
    code["app/ server/ web/"]
    tech["docs/05-architecture.md<br/>docs/work/"]
    iss["개발 이슈 #1~#12<br/>마일스톤 M0~M3"]
  end
  subgraph PRI["routine-fit-planning (private)"]
    plan["docs/01~04, research/"]
    ext["직접 할 일 #23"]
  end
  subgraph LOCAL["~/IdeaProjects/routine-fit"]
    lpub["public 클론"]
    lpri["planning/ (private 클론, gitignore)"]
  end
  PUB --- lpub
  PRI --- lpri
```

```mermaid
gitGraph
  commit id: "4bc9182 공개 시작"
  branch main
  checkout dev
  branch "feat/issue-N-..."
  commit id: "작업 커밋들"
  checkout dev
  merge "feat/issue-N-..." id: "squash만 허용"
  checkout main
  merge dev id: "merge commit만 허용"
```

## 5. 결정과 버린 대안

| 결정 | 버린 대안 | 이유 |
|---|---|---|
| 히스토리를 새로 시작 | 기존 저장소를 public으로 전환, `git filter-repo`로 문서 제거 | 전환은 옛 커밋이 그대로 보이고, filter-repo로 지워도 닫힌 PR 페이지에 diff가 남는다 |
| 옛 저장소 이름을 바꿔 private으로 유지 | 새 private 저장소를 만들어 문서 복사 | 기획 이슈·PR 이력과 댓글을 그대로 둔다 |
| 개발 이슈를 public에 다시 만들기 | 이슈를 private에 두고 public PR이 참조 | `Closes #N`이 같은 저장소에서만 동작한다 |
| 로컬에서 `planning/`을 public 클론 안에 둠 | 두 클론을 나란히 둠 | 한 작업 폴더에서 두 저장소를 같이 연다. `.gitignore`가 막는다 |
| 라이선스 없음 | MIT 등 | 코드는 열람만 허용한다 |
| ruleset을 브랜치별로 둘 | 하나로 두고 머지 방식은 관례로 | 출시 PR을 실수로 squash하면 `dev`·`main` 이력이 갈라진다. 설정으로 막는다 |
| 공개 커밋에 GitHub noreply 이메일 | 개인 이메일 | 공개 이력에 개인 이메일이 남지 않게 한다 |

## 6. 동작 확인 방법

```bash
# 비공개 경로가 이력에 없다 (0)
git clone https://github.com/geonyeop123/routine-fit.git /tmp/rf && git -C /tmp/rf log --all --name-only --format= | grep -cE '^docs/(0[1-4]-|research/)'
# 새 클론이 깨끗하다 (빈 출력)
git -C /tmp/rf status --porcelain
# 비밀값 무시 규칙 (exit 0)
bash scripts/check-ignored-secrets.sh
# ruleset (dev: squash, main: merge)
gh api repos/geonyeop123/routine-fit/rulesets --jq '.[].name'
```

전체 증거는 [dod.md](dod.md)의 증거 로그에 있다(판정 VERIFIED).

## 7. 후속·리스크·함정

- **소유자도 `dev`·`main`에 직접 push할 수 없다.** bypass가 없다. 급할 때는 ruleset을 잠시 끄고 다시 켠다.
- **push protection은 알려진 토큰 형식만 막는다.** DB 비밀번호·JWT 키 같은 값은 무시 규칙과 리뷰로 막아야 한다.
- **PR 제목에 이슈 번호를 넣지 않는다.** GitHub가 squash 커밋 제목 끝에 `(#PR)`을 붙인다.
- **옛 번호 주의:** 기획 저장소의 이슈·PR 번호는 이 저장소 번호와 겹친다. 이 저장소 문서에서는 "기획 저장소 #N"으로 적는다.
- **마일스톤에는 날짜를 두지 않는다.** 일정은 기획 저장소에서 관리한다. public 마일스톤은 제목(`M0 준비` 등)만 있고 마감일·설명이 없다. 이슈 본문에도 날짜를 쓰지 않는다.
- **마감일 API 함정:** `due_on`에 `T00:00:00Z`를 넣으면 하루 앞당겨 저장된다. 날짜를 넣어야 할 때는 `T12:00:00Z`로 넣는다.
- **CI 필수 검사**는 #1에서 이 ruleset에 더한다.
