---
feature: 저장소 운영 규칙과 public·private 저장소 분리
slug: issue-8-repo-rules
status: FROZEN
frozen_at: 2026-12-06
verdict_commit: 21eae17
source: 기획 저장소 #8, 2026-12-06 대화(문서 비공개 범위·#8 먼저)
---

## 범위

**포함**

- 저장소 분리: public `routine-fit`(코드·05 아키텍처·docs/work, 새 히스토리), private `routine-fit-planning`(01~04·research, 기존 히스토리)
- public 저장소 규칙: 브랜치 전략(dev 기본, main 출시), 머지 방식, ruleset, 커밋 규칙, PR·이슈 템플릿, `CONTRIBUTING.md`
- 비밀값 관리: `.gitignore` 패턴, `Config.local.xcconfig` 분리, secret scanning·push protection
- 개발 이슈·마일스톤·라벨을 public에 다시 만들고 private 원본 닫기
- `gradlew.bat` 줄바꿈 정규화
- 로컬 폴더 재구성(public 클론 + `planning/` private 클론), 현황판 스크립트·메모리 갱신

**제외**

- CI 워크플로, 필수 상태 체크 지정(#1)
- 배포 워크플로
- 기존 private PR·이슈 내용 수정(닫기와 링크 댓글만)

## 기존 gate 조사

| 찾아본 것 | 있었나 | 쓸 수 있나 |
|---|---|---|
| architecture test | 없음 | - |
| lint 규칙 | 없음(#1) | - |
| custom gradle/npm task | 없음 | - |
| CI job | 없음 (`.github/` 없음) | - |
| GitHub 설정 조회 | `gh api` (2026-12-06 기준선: private, rulesets 403, rebase 허용, 자동 삭제 꺼짐, security_and_analysis null) | T2 검증 명령으로 쓴다 |

## 수용기준

`PUB`=`geonyeop123/routine-fit`, `PRI`=`geonyeop123/routine-fit-planning`, `L`=`~/IdeaProjects/routine-fit`.

| # | 수용기준 (관찰 가능) | 근거 | 출처 | 티어 | 검증 수단 | 검증 명령 | 통과 조건 |
|---|---|---|---|---|---|---|---|
| AC1 | `PUB`가 public이고 기본 브랜치가 `dev`이며 `main`도 있다 | 분리 결정 | `요구` | T2 | `gh` | `gh repo view geonyeop123/routine-fit --json visibility,defaultBranchRef` , `gh api repos/geonyeop123/routine-fit/branches --jq '.[].name'` | `PUBLIC`, `dev`, 브랜치 목록에 `dev`·`main` |
| AC2 | `PUB`를 새로 클론하면 모든 ref의 모든 커밋에 `docs/01-`·`docs/02-`·`docs/03-`·`docs/04-`·`docs/research/` 경로가 하나도 없다 | 숨길 문서가 히스토리로 새지 않는다 | `요구` | T2 | `git` | `git -C <새 클론> log --all --name-only --format=` 출력에서 그 경로 검색 | 0건 |
| AC3 | `PRI`가 private이고, `dev` HEAD에 `docs/01~04`·`docs/research/`가 있으며 `app/`·`server/`·`web/`은 없다 | 기획 문서만 남는다 | `요구` | T2 | `gh` | `gh repo view geonyeop123/routine-fit-planning --json visibility` , `gh api repos/geonyeop123/routine-fit-planning/contents?ref=dev --jq '.[].name'` | `PRIVATE`, 목록에 `docs` 있고 `app`·`server`·`web` 없음 |
| AC4 | `PUB`에 `dev`·`main` 대상 ruleset이 있고, PR 필수·강제 push 금지·삭제 금지 규칙이 활성이다 | 브랜치 전략 | `요구` | T2 | `gh` | `gh api repos/geonyeop123/routine-fit/rulesets` 후 각 id로 `gh api repos/geonyeop123/routine-fit/rulesets/<id>` | `enforcement: active`, 대상 `refs/heads/dev`·`refs/heads/main`, rules에 `pull_request`·`non_fast_forward`·`deletion` |
| AC5 | `PUB` 설정이 squash·merge commit 허용, rebase 금지, 머지 후 브랜치 자동 삭제, secret scanning·push protection 켜짐이다 | 머지 방식·비밀값 | `요구` | T2 | `gh` | `gh api repos/geonyeop123/routine-fit --jq '{allow_squash_merge,allow_merge_commit,allow_rebase_merge,delete_branch_on_merge,security_and_analysis}'` | true, true, false, true, `secret_scanning`·`secret_scanning_push_protection` = enabled |
| AC6 | `PUB` dev에 PR 템플릿, 이슈 템플릿(feature·bug), `CONTRIBUTING.md`(브랜치·커밋·PR·비밀값 규칙)가 있다 | 템플릿·규칙 문서 | `요구` | T2 | `gh` | `gh api 'repos/geonyeop123/routine-fit/contents/.github?ref=dev' --jq '.[].name'` , `gh api 'repos/geonyeop123/routine-fit/contents/.github/ISSUE_TEMPLATE?ref=dev' --jq '.[].name'` | `pull_request_template.md`, `ISSUE_TEMPLATE`, `feature.md`, `bug.md`. `CONTRIBUTING.md`에 4개 절 |
| AC7 | `PUB`에 개발 이슈 12개(기획 저장소의 #7, #12~#22에 대응)가 열려 있고 마일스톤 M0~M3, 라벨이 붙어 있다. `PRI`의 원본 12개는 새 이슈 링크 댓글과 함께 닫혀 있다 | 이슈 이전 | `추론` (transfer 불가로 생긴 작업) | T2 | `gh` | `gh issue list -R geonyeop123/routine-fit --state open --json number,milestone,labels` , `gh issue list -R geonyeop123/routine-fit-planning --state open --json number` | PUB 12개, 모두 milestone 있음. PRI의 열린 이슈는 #23 하나 |
| AC8 | 비밀값 파일 표본이 무시된다: `.env`, `server/.env.prod`, `app/release.jks`, `keystore.properties`, `AuthKey_X.p8`, `x.p12`, `x.mobileprovision`, `google-services.json`, `GoogleService-Info.plist`, `app/iosApp/Configuration/Config.local.xcconfig`, `planning/` | 비밀값 유출 방지 | `요구` | T1 | `신규스크립트` `scripts/check-ignored-secrets.sh` | `bash scripts/check-ignored-secrets.sh` | exit 0 |
| AC9 | `PUB`를 새로 클론한 직후 `git status --porcelain` 출력이 비어 있다 | 줄바꿈 정규화 | `리뷰` (기획 저장소 #8 착수 중 발견) | T2 | `git` | `git -C <새 클론> status --porcelain` | 출력 없음 |
| AC10 | `PUB` 문서에 비공개 문서로 가는 링크가 없다 | 공개 문서의 깨진 링크 방지 | `추론` | T2 | `git grep` | `git -C <새 클론> grep -nE '\]\((\.\./)*(0[1-4]-[a-z-]+\.md\|research/)' -- docs` | 0건 |
| AC11 | `L`이 `PUB` 클론이고, `L/planning`이 `PRI` 클론이며, 두 곳 모두 `git status --porcelain`이 비어 있다 | 로컬 작업 구조 | `요구` (다른 저장소 활용) | T2 | `git` | `git -C ~/IdeaProjects/routine-fit remote get-url origin` , `git -C ~/IdeaProjects/routine-fit/planning remote get-url origin` , 각 `status --porcelain` | origin이 각각 PUB·PRI, 출력 없음 |

**기준 개수**: 11개

**분할하지 않는 이유**: 저장소 분리는 한 번에 끝내야 하는 이전 작업이다. 나누면 이슈·링크·설정이 반쯤 옮겨진 상태로 다른 작업(#1)이 시작된다. 규칙(템플릿·ruleset·비밀값)은 새 public 저장소의 첫 상태로 들어가야 해서 분리 작업과 떼기 어렵다.

**티어 강등 사유**

- AC1~AC7, AC9~AC11 → T2: GitHub 설정과 원격 저장소 상태라 저장소 안의 테스트로 잴 수 없다. `gh`·`git` 명령의 출력을 기대값과 비교한다. AC8만 저장소 안에서 재현할 수 있어 스크립트(T1)로 둔다.

## 검사 산출물

| 스크립트 | 경로 | 정상 표본 (통과해야 함) | 위반 표본 (잡아야 함) | 증명 |
|---|---|---|---|---|
| 비밀값 무시 검사 | `scripts/check-ignored-secrets.sh` | AC8의 표본 경로 전부가 `git check-ignore --no-index`로 무시됨 | `.gitignore`에서 `.env` 줄을 지운 상태 → exit 1, 빠진 경로 이름 출력 | 증거 로그에 두 실행을 남긴다 |

## 회귀 방어선

| # | 지켜야 할 동작 | 검증 명령 |
|---|---|---|
| R1 | 서버 빌드·테스트가 그대로 통과한다 | `./server/gradlew -p server build` |
| R2 | Android 빌드가 그대로 통과한다(`Config.xcconfig` 수정과 무관하지만 앱 빌드 확인) | `./app/gradlew -p app :androidApp:assembleDebug` |

## 증거 로그

> 구현 중 append only.

### 기준선 (구현 전, 2026-12-06 `820c496`)

```
$ gh repo view geonyeop123/routine-fit-planning --json visibility
GraphQL: Could not resolve to a Repository with the name 'geonyeop123/routine-fit-planning'.
$ gh repo view geonyeop123/routine-fit --json visibility,defaultBranchRef
PRIVATE / dev
$ gh api repos/geonyeop123/routine-fit/rulesets
403 Upgrade to GitHub Pro or make this repository public to enable this feature.
$ gh api repos/geonyeop123/routine-fit --jq '{...}'
{"allow_merge_commit":true,"allow_rebase_merge":true,"allow_squash_merge":true,"delete_branch_on_merge":false,"sa":null}
$ git check-ignore --no-index (.env, server/.env.prod, app/release.jks, Config.local.xcconfig, AuthKey_X.p8, planning/docs/x.md)
모두 NOT ignored
$ grep -rn '0[1-4]-[a-z]|research/' docs/05-architecture.md docs/work | wc -l
5
$ git status --porcelain (새 worktree)
 M app/gradlew.bat
 M server/gradlew.bat
```

### 분리 실행 (2026-12-06)

- 기획 저장소 이름 변경 → public 저장소 생성, 초기 커밋 `4bc9182`(부모 없음, 작성자 noreply 이메일)를 `dev`·`main`에 push.
- 설정·ruleset·라벨 9개·마일스톤 4개·이슈 12개(#1~#12, 번호 대응 일치) 생성, 기획 저장소 원본 12개는 링크 댓글과 함께 닫음.
- 기획 저장소 정리 PR(기획 저장소 PR #27) squash 머지, 기획 저장소 #8 닫힘.
- 로컬: 옛 폴더를 `routine-fit-old`로 옮기고 public 클론 + `planning/`(private 클론) 구성, 현황판 스크립트를 두 저장소에서 읽도록 바꿈.

### 최종 리뷰 반영 (2026-12-06)

- 마일스톤 마감일이 하루 앞당겨져 있던 것을 원본과 같게 고침. 이후 사용자 결정으로 public 마일스톤의 마감일·설명과 제목의 날짜를 지웠다(일정은 기획 저장소에서 관리).
- ruleset을 브랜치별 두 개로 나눔: `dev`는 squash만, `main`은 merge commit만. AC4의 규칙(PR 필수·강제 push 금지·삭제 금지)은 그대로다.
- squash 커밋 제목을 PR 제목으로, merge commit은 PR 제목·본문으로 설정. wiki 끔, Dependabot 알림·비공개 취약점 신고 켬.
- `CONTRIBUTING.md`: push protection 범위, 브랜치별 머지 방식 강제, 소유자 직접 push 불가, PR 제목 규칙을 실제 설정에 맞춤. `*.env`·`*.pem`·`*.key` 무시와 검사 표본 3개 추가.

### Gate 2 (2026-12-06, 브랜치 `docs/issue-8-split-record` @ `21eae17`, 새 클론은 public `dev` @ `4bc9182`)

AC7 주: 라벨이 없는 #1은 원본(기획 저장소 #7)에도 라벨이 없었다. 원본과 같은 라벨을 붙였다.

```
$ gh repo view geonyeop123/routine-fit --json visibility,defaultBranchRef; gh api repos/geonyeop123/routine-fit/branches
PUBLIC / dev
dev,main
$ git -C <새 클론> log --all --name-only --format= | grep -cE "^docs/(0[1-4]-|research/)"
0
$ gh repo view geonyeop123/routine-fit-planning --json visibility; contents?ref=dev; contents/docs?ref=dev
PRIVATE
.gitignore,README.md,docs
01-item-sketch.md,02-market-analysis.md,03-mvp-roadmap.md,04-feature-spec.md,research
$ gh api repos/geonyeop123/routine-fit/rulesets/<id> (각각)
dev 보호 active ["refs/heads/dev"] ["deletion","non_fast_forward","pull_request"] merge=["squash"] approvals=0 bypass=0
main 보호 active ["refs/heads/main"] ["deletion","non_fast_forward","pull_request"] merge=["merge"] approvals=0 bypass=0
$ gh api repos/geonyeop123/routine-fit --jq {...}
squash=true merge=true rebase=false auto_delete=true secret_scanning=enabled push_protection=enabled squash_title=PR_TITLE
$ gh api repos/geonyeop123/routine-fit/contents/.github(/ISSUE_TEMPLATE)?ref=dev; grep "^## " CONTRIBUTING.md
ISSUE_TEMPLATE,pull_request_template.md
bug.md,config.yml,feature.md
## 1. 브랜치 전략 ## 2. 커밋 규칙 ## 3. PR 규칙 ## 4. 비밀값 관리 
$ gh issue list (PUB open: 개수, 마일스톤 없는 수, 라벨 없는 번호) / (PRI open 번호)
12 / 0 / [1]
[23]
$ gh issue view N -R geonyeop123/routine-fit-planning (닫힌 원본 12개의 상태)
     12 CLOSED
$ bash scripts/check-ignored-secrets.sh  (브랜치 docs/issue-8-split-record)
exit=0
$ git -C <새 클론> status --porcelain
(빈 출력)
$ git -C <새 클론> grep -nE "\]\((\.\./)*(0[1-4]-[a-z-]+\.md|research/)" -- docs
(0건, exit=1)
$ git -C L remote get-url origin; git -C L/planning remote get-url origin; status --porcelain 둘
https://github.com/geonyeop123/routine-fit.git
https://github.com/geonyeop123/routine-fit-planning.git
(빈 출력)
$ ./server/gradlew -p server build ; ./app/gradlew -p app :androidApp:assembleDebug
R1 exit=0
R2 exit=0
```

## 사람 확인 (T4)

없음.

## 변경 요청

| 대상 | 변경 전 | 변경 후 | 사유 | 승인 |
|---|---|---|---|---|
| source·기존 gate 조사·AC7·AC9·분할 사유의 이슈 번호 표기 | `#7`, `#8`, 이슈 URL | public 번호(`#1`) 또는 `기획 저장소 #N` | public 저장소에서는 이슈 번호가 새로 시작해 옛 번호가 다른 이슈를 가리킨다. 기준의 의미는 바꾸지 않았다(표기만) | 편집 변경, 완료 보고에서 사용자에게 알림 |

## 최종 판정

```
DoD VERDICT: issue-8-repo-rules @ 21eae17
  수용기준 표:     11개  (T1 1 · T2 10 · T3 0 · T4 0)
  T1/T2 자동:      11개 중 11개 PASS
  T3 기록 제출:    0개
  T4 사람 확인:    0개
  회귀 방어선:     R1·R2 PASS
  변경 요청:       1건 (이슈 번호 표기만, 기준 의미 불변)
  => VERIFIED
```
