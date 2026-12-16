# 아키텍처 설계

- 관련 이슈: 기획 저장소 #5 아키텍처 설계 (선행: 기획 저장소 #3 MVP 범위 및 로드맵, 기획 저장소 #4 기능 명세)
- 상태: 초안
- 표기: **(확정)** 은 사용자가 정한 것, **(제안)** 은 이 문서가 정한 것이라 고칠 수 있다.

## 결정

| 항목 | 결정 |
|---|---|
| 앱 | Kotlin Multiplatform + Compose Multiplatform. 위젯만 iOS는 SwiftUI, Android는 Glance **(확정)** |
| 서버 | Spring Boot + Kotlin, Postgres **(확정)** |
| 호스팅 | 호스트 한 대에 Docker로 올린다. 이미지는 amd64·arm64 둘 다 만들어 어느 호스트로든 옮길 수 있게 한다 **(확정)** |
| 데이터베이스 | 서버와 같은 기기에 Docker로 Postgres를 두고, 매일 외부 저장소로 백업 **(확정)** |
| 알림 | 모두 기기 안의 로컬 알림. 서버 푸시는 MVP에 없다 **(확정)** |
| 동기화 | 사용자별 버전 번호를 쓰는 커서 방식, 충돌은 항목 단위로 나중 수정이 이긴다 **(확정)** |
| 인증 | 첫 실행 때 익명 계정, 카카오·Apple 로그인은 그 계정에 잇는다. 카카오는 회원번호만 쓰므로 사업자 등록 없이 된다 **(제안)** |

## 목적과 제약

서버와 앱을 Kotlin 한 언어로 만든다. 서버는 Spring Boot + Kotlin, 앱은 Kotlin Multiplatform이다. **(확정)**

앱은 Kotlin 하나로 iOS와 Android를 함께 만든다. 서버 프레임워크는 Spring이다.

일정은 기획 저장소 #3을 따른다.

## 1. 기술 스택

| 영역 | 선택 | 메모 |
|---|---|---|
| 앱 공통 | Kotlin Multiplatform | 실시간 규칙(판정 원칙 참고), 로컬 DB, 동기화, 이벤트 큐를 공유 모듈에 둔다 |
| 앱 화면 | Compose Multiplatform | iOS 지원은 1.8.0(2025-05)에 Stable이 됐다 |
| 로컬 DB | SQLDelight **(제안)** | iOS 위젯(Swift)이 같은 SQLite 파일을 읽어야 해서, 스키마가 SQL로 드러나는 쪽을 골랐다 |
| iOS 위젯 | SwiftUI + WidgetKit, App Intents | iOS 17 이상의 위젯 버튼으로 체크한다 **(제안)** |
| Android 위젯 | Jetpack Glance | Kotlin |
| 카카오 로그인 | 플랫폼별 카카오 SDK | KMP용 공식 SDK가 없어 iOS·Android 각각 붙이고 공유 모듈에서는 결과 토큰만 다룬다 **(제안)** |
| 서버 | Spring Boot 4 + Kotlin, JDK 21 **(제안)** | Spring Boot 4.0은 2025-11에 나왔다. |
| DB 접근 | Spring `JdbcClient` + Flyway **(제안)** | 동기화 쿼리("버전 N 이후 변경")를 SQL로 직접 쓰는 편이 읽기 쉽다 |
| DB | PostgreSQL 17 **(제안)** | 이벤트 속성은 `jsonb` |
| 약관 웹 | 정적 HTML, GitHub Pages **(확정)** | 같은 저장소의 Actions로 배포해 계정·토큰이 더 필요 없다. 운영자 연락처는 배포 때 환경 변수로 넣는다(`web/README.md`). 관리자 대시보드는 출시 후에 정한다 |

## 2. 전체 구조

```
┌─────────────── 앱 (iOS·Android) ───────────────┐
│ Compose Multiplatform 화면                       │
│ 공유 모듈: 실시간 규칙(com.routinefit.rule),      │
│           SQLDelight DB, 동기화, 이벤트 큐        │
│ 로컬 알림 예약                                    │
│ 위젯: iOS SwiftUI / Android Glance               │
│       (같은 DB 파일을 읽고 쓴다)                   │
└───────────────┬─────────────────────────────────┘
                │ HTTPS (JSON)
┌───────────────▼──────── 서버 1대 ───────────────┐
│ Caddy (HTTPS) → Spring Boot (Kotlin)            │
│   계정·인증 / 동기화 / 이벤트 수집               │
│ PostgreSQL                                       │
│ 매일 pg_dump ──────────────▶ 외부 저장소 (R2 등)  │
└──────────────────────────────────────────────────┘
약관 웹: 정적 페이지 (GitHub Pages)
```

### 판정 원칙

판정은 서버가 한다. 스트릭 최종값, 놓친 날, 간소화 제안, 황금티켓, 추천이 판정이다. **(확정)**

앱은 실시간 이유가 있는 값만 계산한다. 이유는 세 가지다. **(확정)**

| 이유 | 뜻 |
|---|---|
| `WIDGET` | 위젯이 서버 없이 오늘 상태를 그려야 한다 |
| `NOTIFICATION` | 알림 문구와 예약이 서버 없이 맞아야 한다 |
| `CHECK_FEEDBACK` | 체크하는 순간 화면이 바로 반응해야 한다 |

- 앱이 계산한 값은 임시값이다. 동기화로 서버 값이 오면 덮어쓴다.
- 앱 규칙은 `com.routinefit.rule` 패키지에만 두고, 공개 함수마다 `@Realtime(reason, confirmedBy)`를 붙인다.
- 서버가 사용자 시간대를 계정에 저장하는 것과, 동기화 응답(pull)에 판정 결과를 싣는 것은 **(제안)**이다.
- 날짜는 기기 시간대에서 04:00에 시작하는 논리 날짜다(00:00~03:59는 전날). 앱의 체크 기록 날짜(`day_record.date`, YYYY-MM-DD)와 서버 판정이 같은 경계를 쓴다. **(제안)**

근거는 두 가지다. 앱 변경은 심사와 업데이트를 거쳐 늦게 퍼지고, 서버 판정은 배포로 바로 고칠 수 있다. 다만 위젯·알림·오프라인에서는 실시간 값을 기기에서 계산해야 한다.

## 3. 앱

### 공유 모듈과 위젯

iOS 위젯은 앱과 다른 프로세스에서 돈다. 앱과 위젯이 App Group 공유 폴더에 둔 SQLite 파일 하나를 함께 쓴다. **(제안)**

위젯에서 체크하면 앱을 열지 않아도 바로 서버로 올린다. 위젯만 쓰는 사용자가 리텐션에서 이탈로 잡히지 않게 하려는 것이다(기획 저장소 #4 9장). **(확정)**

- iOS: 위젯의 App Intent가 체크를 SQLite에 쓰고, 같은 행을 `POST /sync/push`로 보낸다. 토큰은 키체인 접근 그룹으로 앱과 함께 쓴다. 보내지 못하면 SQLite에 남은 변경을 다음에 앱이 올린다. **(제안)**
- Android: Glance 위젯은 앱 프로세스에서 돌아서 공유 모듈을 그대로 부르고, WorkManager로 동기화를 예약한다. **(제안)**
- 위젯에서 체크한 것도 `routine_checked`(체크한 곳: 위젯) 이벤트로 함께 보낸다. 서버는 이것으로 그날을 활동일로 센다.

위젯 코드에서 공유 모듈(Kotlin)을 부를지, Swift에서 SQLite를 직접 다룰지는 기능 개발 시작 전에 시험해 보고 정한다. 위젯은 오늘 루틴 목록을 읽고 체크 한 줄을 쓰는 정도라 Swift 직접 접근도 감당할 만하다.

### 로컬 알림

하루 세 번 묶음 알림과 정확한 시각 알림을 앱이 기기에 예약한다(기획 저장소 #4 4장).

- **예약 범위.** iOS는 앱 하나가 예약해 둘 수 있는 로컬 알림이 64개다. 앞으로 14일 치만 예약하고, 앱을 열거나 체크할 때마다 다시 채운다. 14일 넘게 앱도 위젯도 안 쓰면 알림이 멈춘다. **(제안)**
- **문구.** 점심·저녁 알림에는 남은 루틴 이름이 들어간다. 그래서 체크할 때마다 그날 알림을 지우고 다시 예약한다.
- **iOS 위젯에서 체크했을 때.** 위젯의 App Intent에서 그날 알림을 지우고 다시 예약할 수 있는지 확인하지 못했다. 기능 개발 시작 전에 먼저 시험한다. 안 되면 점심·저녁 알림 문구를 "오늘 남은 루틴을 확인해 보세요"로 바꾸고, 다 끝낸 날에도 알림이 한 번 더 갈 수 있음을 받아들인다. **(제안)**

### 이벤트 큐

이벤트는 앱 DB의 큐에 쌓았다가 앱이 열릴 때와 30초마다 묶어서 보낸다. 이벤트마다 앱이 만든 id(UUIDv7)를 붙여 서버가 중복을 버린다. **(제안)**

## 4. 서버

Spring Boot 앱 하나에 세 기능을 둔다. MVP 규모에서 서비스를 나눌 이유가 없다. **(제안)**

| 기능 | 주요 API | 메모 |
|---|---|---|
| 계정·인증 | `POST /accounts/anonymous`, `POST /auth/kakao`, `POST /auth/apple`, `POST /auth/refresh`, `GET /accounts/me`, `DELETE /accounts/me`, `POST /auth/logout` | 7장 |
| 동기화 | `POST /sync/push`, `GET /sync/pull?since={version}` | 요청·응답 모양과 합치기 규칙은 6장. 이벤트와 같이 Bearer 인증이고 계정이 없거나 삭제됐으면 401 |
| 이벤트 | `POST /events` | 요청 `{platform, appVersion, events[≤100]}`, 응답 `{accepted, duplicates, rejected}`. 8장 |

패키지는 기능별로 나눈다(`account`, `sync`, `event`). 멀티 모듈은 쓰지 않는다. **(제안)**

기능 안의 계층은 `web → application → domain ← persistence`다. 저장소 인터페이스는 `domain`에 두고 `persistence`가 구현한다. `domain`은 Spring·JDBC·Jackson·JPA에 의존하지 않는다. 다른 기능은 `application`으로만 부른다. **(확정)**

서버의 이 규칙은 ArchUnit이, 앱의 판정 경계는 Konsist가 검사한다. 규칙을 바꾸면 검사 코드와 이 문서를 같은 PR에서 고친다(`CONTRIBUTING.md` 코드 규칙).

## 5. 데이터 모델

테이블과 핵심 열만 적는다. 나머지 열은 구현 때 정한다. **(제안)**

| 테이블 | 핵심 열 | 메모 |
|---|---|---|
| `account` | `id`, `status`(anonymous/linked/deleted), `sync_version`, `created_at` | `sync_version`은 이 계정의 마지막 변경 번호 |
| `auth_identity` | `account_id`, `provider`(kakao/apple), `provider_user_id` | (provider, provider_user_id) 유일 |
| `refresh_token` | `account_id`, `parent_id`, `token_hash`, `expires_at`, `used_at`, `retire_at` | 토큰은 해시만 저장한다. `parent_id`는 이 토큰을 만든 갱신에 쓰인 토큰으로, 회전 계보를 이룬다. `retire_at`이 지나면 거절한다 |
| `routine` | `id`(앱이 만든 UUIDv7), `account_id`, `name`, `target_count`(1..20), `short_name`, `original_name`, `original_schedule`(jsonb), `original_target_count`, `completion_method`(`manual`만), `deleted`, `deleted_on`, `version`, `client_updated_at`, `updated_at` | 현재 주기 열은 두지 않는다. 주기는 `routine_schedule` 한 곳에만 있고 가장 늦은 `effective_from` 행이 현재 주기다. `deleted_on`은 삭제한 날(기기 현지)로, `deleted`와 함께 있거나 함께 없다. 알림 시간대·정확한 시각·추천 id 열은 그 기능을 만들 때 널 허용 열로 더한다. **(제안)** |
| `routine_schedule` | `routine_id`, `account_id`, `effective_from`, `schedule`(jsonb), `version`, `client_updated_at`, `updated_at` | 주기를 바꿀 때마다 한 행. (routine_id, effective_from)이 키다. `schedule`은 `{"type":"weekdays","days":[1,3,5]}`(ISO 요일 번호, 월=1..일=7)이고 이후의 주 N일은 `type`만 늘린다. `account_id`는 pull·지표 조회를 위해 복사해 둔 값이라 외래 키가 아니다. 소유는 `routine`을 거쳐 정해지고, 계정 삭제·합치기 때 동기화 데이터를 어떻게 할지는 #9에서 정한다. 그날의 예정 여부는 그날 유효한 주기로 계산한다 |
| `day_record` | `account_id`, `routine_id`, `date`, `target_count`, `count`, `version`, `client_updated_at`, `updated_at` | (account_id, routine_id, date)가 키다. `target_count`(1..20)는 그날 기록 당시의 목표 횟수, `count`(0..20)는 그날 한 횟수다. 체크하거나 풀 때만 행이 생긴다. 놓친 날은 행이 없고, 기록이 없으면 0회로 본다. `account_id`는 `routine_schedule`과 같은 이유로 복사해 둔 값이라 외래 키가 아니다 |
| `streak_ticket` | `account_id`, `week_start`(월요일), `used_date`, `version`, `client_updated_at` | (account_id, week_start) 유일. 한 주에 한 행 |
| `routine_state` | `routine_id`, `simplify_declined_until`, `simplified_at`, `version`, `client_updated_at` | 간소화 거절·적용 상태. 놓친 횟수는 기록에서 다시 계산한다 |
| `event` | `id`, `account_id`, `name`, `props`(jsonb), `occurred_at`, `local_date`(기기 현지 날짜), `received_at`, `platform`, `app_version` | `account_id`는 외래 키가 아니다. 계정 삭제 때 무작위 대체 id로 바뀌기 때문이다(8장) |

## 6. 동기화

버전 커서 방식을 쓴다. **(확정)**

1. 서버는 계정마다 `sync_version`을 하나 갖고, 행이 바뀔 때마다 1 올려 그 행의 `version`에 적는다.
2. 앱은 "마지막으로 받은 버전"을 기억한다. `GET /sync/pull?since=120`은 버전 120보다 큰 행만 돌려준다.
3. 앱은 바뀐 행을 `POST /sync/push`로 보낸다. 행마다 앱이 고친 시각(`client_updated_at`)이 들어간다.
4. 서버는 행 단위로 비교해 `client_updated_at`이 더 늦은 쪽을 남긴다. 진 쪽은 버리고, 다음 pull에서 앱이 이긴 값을 받는다. 날짜별 기록의 횟수만 아래 "기록 합치기"를 따른다.
5. 삭제는 행을 지우지 않고 `deleted`로 표시한다.

### push와 pull 계약

`POST /sync/push`와 `GET /sync/pull`은 Bearer 인증이고 익명·로그인 계정이 같다. 위젯은 앱을 열지 않고 기록 한 줄만 올릴 수 있어야 하므로 세 배열(`routines`, `schedules`, `records`)은 모두 생략할 수 있다. **(제안)**

| | 요청 | 응답 |
|---|---|---|
| push | `{sentAt, routines[], schedules[], records[]}`. 세 배열 합쳐 500행까지. 기록 행은 `{routineId, date, count, targetCount, baseVersion, clientUpdatedAt}` | `{version, rejected[], records[]}`. `version`은 커밋 시점 계정의 `sync_version`. `records`는 아래 "기록 합치기" 참고 |
| pull | `since`(마지막으로 받은 버전. 빼면 0) | `{version, hasMore, routines[], schedules[], records[]}`. 행마다 `version`이 붙는다. 삭제된 루틴도 싣는다 |

- 행 하나가 틀려도 묶음 전체를 실패시키지 않는다. 틀린 행은 `rejected`에 `{type, 키, reason}`으로 돌려주고 나머지는 처리한다. 그래야 앱·위젯 큐가 틀린 행 하나 때문에 영영 막히지 않는다. **(제안)**
- `reason`은 둘이다. `INVALID`는 형식·범위 위반이나 다른 계정의 루틴 id라 다시 보내도 같으니 앱이 버린다. `UNKNOWN_ROUTINE`은 그 계정에 그 루틴이 아직 없는 것(위젯이 동기화 전의 루틴을 체크한 경우)이라 앱이 남겨 두고 루틴을 올린 뒤 다시 보낸다.
- `rejected`에 없는 행은 반영됐거나 서버의 더 새 값에 진 것이다. 어느 쪽이든 앱은 그 행의 "보낼 것" 표시를 지우고 pull로 서버 값을 받는다. 기록 행은 push 응답의 `records`로 바로 받는다.
- 행 검증: 이름류(`name`·`shortName`·`originalName`)는 1..200자이고 공백만 있거나 NUL이 있으면 안 된다. `targetCount`·`originalTargetCount`는 1..20, `count`는 0..20, `completionMethod`는 `manual`이다. 날짜는 `yyyy-MM-dd`이고 2000년 이후여야 하며, 기록 날짜는 받은 시각의 UTC+14 날짜 이하여야 한다. `deleted=true`면 `deletedOn`이 있어야 하고 `false`면 없어야 한다. 시계 보정을 더한 뒤의 수정 시각이 2000년보다 앞서면 그 행은 `INVALID`다. 이 값들은 서버가 내려보내는 값이 늘 범위 안이도록 하는 경계다. **(제안)**
- 날짜의 상한(받은 시각의 UTC+14 날짜)은 기록 날짜에만 둔다. `effectiveFrom`(주기 변경은 미래 날짜부터 적용될 수 있다)과 `deletedOn`에는 상한을 두지 않는다. **(제안)**
- 묶음 전체가 400(본문 `{"code":"INVALID_REQUEST"}`)인 경우: 본문이 객체가 아님, `sentAt`이 없거나 오프셋 있는 ISO-8601이 아님, 배열 자리에 배열이 아닌 값이 있음, 합계 501행 이상. `null` 배열은 빈 배열로 본다. `sentAt`과 `clientUpdatedAt`은 2000..9999년이어야 한다. `sentAt`이 범위 밖이면 묶음 전체가 400이고, `clientUpdatedAt`이 범위 밖이면 그 행만 `INVALID`다. **(제안)**
- pull은 `version > since`인 행을 버전 순으로 한 페이지 최대 500개 준다. `hasMore=true`면 응답 `version`은 이번에 준 마지막 행의 버전이니 앱이 그 값으로 다시 부른다. 아니면 계정의 `sync_version`이다. `since`가 음수이거나 숫자가 아니면 400이다. 세 테이블을 한 `REPEATABLE READ` 읽기 트랜잭션에서 읽어, 문장 사이에 커밋이 끼어 커서를 건너뛰게 하지 않는다. 페이지는 의존 순서가 아니라 버전 순서라, 한 페이지에 그 루틴이 다음 페이지에 오는 주기·기록이 실릴 수 있다. 앱은 `hasMore=false`인 페이지를 받을 때까지 이런 행을 버리지 않고 받아 둔다. **(제안)**

### 기록 합치기

두 기기가 같은 날을 오프라인으로 따로 체크하면 나중 수정만 남기는 것으로는 한쪽 횟수가 사라지고, 항상 큰 값을 남기면 되돌리기(-1)가 서버에 한 번 올라간 뒤에는 반영되지 않는다. 그래서 앱이 그 기록을 마지막으로 받은 `version`을 `baseVersion`으로 같이 보내고(받은 적 없으면 0), 서버가 이렇게 합친다. `baseVersion`을 보내는 방식은 **(제안)**이고, 같을 때와 다를 때의 규칙은 아래 **(확정)** 표시를 따른다.

- 서버에 행이 없으면 넣는다.
- `baseVersion`이 서버 행의 `version`과 같으면 같은 기기가 최신을 보고 이어서 고친 것이라 들어온 값을 그대로 쓴다(되돌리기 포함). **(확정)**
- 다르면 다른 기기와 겹친 것이라 `count`는 큰 값을 남긴다. **(확정)**
- 겹쳤을 때 `target_count`는 나중 수정이 이기고 `client_updated_at`은 큰 값을 남긴다. **(제안)**
- 합친 결과가 서버 값과 같으면 쓰지 않고 버전도 올리지 않는다. 그래서 재전송은 아무것도 바꾸지 않는다. **(제안)**

앱의 `baseVersion`이 서버 `version`보다 높아도 "같지 않음"이라 겹침으로 보고 큰 값을 남긴다. 한 push에 같은 키의 행이 둘이면 앞에서부터 차례로 합친다(두 번째 행은 첫 행의 결과와 합친다). **(제안)**

push 응답의 `records`는 거절하지 않은 기록 행마다 이번 병합 뒤의 서버 값 `{routineId, date, count, targetCount, version}`을 준다. 병합이 행을 바꾸지 않았어도 싣고, 기록을 보내지 않았으면 빈 배열이다. 앱과 위젯은 그 기록의 `baseVersion`을 이 `version`으로, 화면 횟수를 이 `count`로 바꾼다. 위젯은 pull하지 않으므로, 이 값이 없으면 체크를 올린 직후 되돌릴 때 `baseVersion`이 어긋나 되돌리기가 큰 값에 먹힌다. **(제안)**

응답이 유실된 뒤 같은 기기가 되돌리면 `baseVersion`이 어긋나 겹침으로 보고 큰 값이 남는다. 드문 경우라 받아들인다. **(제안)**

루틴과 주기는 나중 수정이 이긴다. 들어온 시각이 서버 값보다 엄격히 늦을 때만 바꾼다. **(제안)**

삭제는 시각과 상관없이 이기고 되돌리지 않는다. 한 번 `deleted=true`가 되면 더 늦은 수정도 `deleted`를 `false`로 바꾸지 못한다(이름 같은 다른 필드는 나중 수정이 이긴다). 두 기기가 다른 날 지웠으면 `deleted_on`은 이른 날이다. 앱에 되살리기 기능이 없고, 오프라인 이름 수정이 지운 루틴을 살리는 것을 막기 위해서다. **(제안)**

### 버전 잠금

push는 트랜잭션 시작에 `AccountService.lockForSync`로 계정 행을 `FOR UPDATE`로 잠그고, 커밋까지 쥔다. 바뀐 행마다 버전을 1씩 배정하고 끝에 `AccountService.advanceSyncVersion`으로 `sync_version`을 적는다. 한 계정의 push가 한 줄로 서므로 버전 순서가 커밋 순서와 같아지고, pull 커서가 늦게 커밋된 작은 번호를 건너뛰지 않는다. 같은 계정의 이벤트 수집(`FOR SHARE`)은 push가 끝날 때까지 잠깐 기다린다. `lockForSync`와 `advanceSyncVersion`은 부른 쪽 트랜잭션을 요구한다(`Propagation.MANDATORY`). pull이 쓰는 `syncVersionIfActive`는 잠금 없이 부른 쪽 트랜잭션에 합류하는 보통 `@Transactional`이다. **(제안)**

"그날 예정이던 루틴과 완료 여부"(기획 저장소 #4 7장)는 행으로 미리 만들지 않고 계산한다. 그날 예정 여부는 `routine_schedule`에서 그날 유효한 주기로, 완료 여부는 `day_record`로 정한다. 행이 없으면 놓친 것이다. 앱을 열지 않은 날의 행을 누가 채울지, 기기 둘이 같은 날을 다르게 채우면 어떻게 할지를 따질 필요가 없어진다. 루틴을 지워도 주기 이력은 남겨 지난 기록을 계산할 수 있게 한다. **(제안)**

황금티켓은 주마다 한 행(`streak_ticket`)이다. 기기 둘이 같은 주의 서로 다른 날에 티켓을 자동으로 써도 같은 행을 고치는 것이라, 나중 수정이 이기고 한 주에 한 장만 남는다. 진 기기는 다음 pull에서 그 주의 사용일을 바꾼다. **(제안)**

이 앱의 데이터는 충돌이 드물다. 체크 기록은 (루틴, 날짜)마다 완료 여부 하나라서, 두 기기가 같은 날 같은 루틴을 다르게 체크한 경우만 부딪힌다. 루틴 이름을 두 기기에서 오프라인으로 동시에 고치는 경우는 나중 수정이 이긴다. 이 정도 손실은 받아들인다. **(제안)**

기기 시계가 틀리면 `client_updated_at` 비교가 어긋난다. 5분 넘는 미래 시각을 받은 시각으로 바꾸면, 응답이 유실돼 다시 보낼 때마다 더 늦은 시각이 되어 매번 이기고 그 사이 다른 기기의 더 새 수정까지 덮는다. 그래서 push 요청에 기기의 보낸 시각 `sentAt`을 싣는다. `sentAt`은 큐에 넣은 시각이 아니라 보낼 때마다(재전송 포함) 새로 찍는 기기 시계 값이다. `|sentAt - 받은 시각|`이 5분을 넘으면 기기 시계 오차로 보고, 그 요청의 모든 `clientUpdatedAt`에 `(받은 시각 - sentAt)`을 더한다. 오차는 재전송 사이에 거의 같아 보정된 시각이 안정되고, 실제로 먼저 한 수정은 실제로 진다. 보정 뒤에도 받은 시각 + 5분보다 늦은 시각은 받은 시각으로 자른다(안전장치). 이벤트 수집의 시각 보정(`occurredAt`을 받은 시각으로 바꿈)은 8장 그대로다. **(제안)**

동기화 시점은 앱 시작, 앱이 앞으로 나올 때, 체크 직후(2초 묶음), 앱이 뒤로 갈 때다. 백그라운드 주기 동기화는 MVP에 넣지 않는다. **(제안)**

## 7. 인증

### 익명 계정

첫 실행 때 앱이 `POST /accounts/anonymous`를 부르면 서버가 계정을 만들고 액세스 토큰(JWT, 1시간)과 리프레시 토큰을 준다. 토큰은 기기에 두고, 플랫폼별 저장 방식은 아래 두 항목에 적는다. iOS 키체인은 앱을 지웠다 깔아도 남아서 같은 익명 계정으로 이어진다(기획 저장소 #4 9장). **(제안)**

- **Android 저장.** Android Keystore의 AES-GCM 키로 토큰을 암호화해 SharedPreferences에 두고, 자동 백업(클라우드 백업·기기 간 이전)에서 뺀다. EncryptedSharedPreferences는 지원 중단이라 쓰지 않는다. Keystore 키는 백업되지 않아서, 암호화된 값만 새 기기로 복원되면 풀 수 없는 값이 남기 때문에 백업에서 뺀다. 풀 수 없는 값을 만나면 앱은 토큰이 없는 것으로 보고 새 익명 계정을 받는다. **(확정)**
- **iOS 저장.** 키체인 접근성은 `AfterFirstUnlock`이다. 위젯·백그라운드에서도 읽기 위해서다. `ThisDeviceOnly`를 붙이지 않아서 기기 백업으로 새 아이폰에 옮기면 익명 계정도 따라간다. 단, 백업에 든 리프레시 토큰이 아직 받아 주는 토큰일 때만이다. 백업한 뒤 원래 기기가 토큰을 새로 받아 쓰면 백업 속 토큰은 60초 뒤부터 거절되므로, 그런 백업으로 복원한 아이폰은 새 익명 계정을 받는다. iCloud 키체인 동기화는 켜지 않는다. **(제안)**

익명 계정은 리프레시 토큰이 유일한 열쇠라, 잃으면 계정과 데이터를 함께 잃는다. 그래서 아래처럼 한다. **(제안)**

- 익명 계정의 리프레시 토큰은 만료시키지 않는다. 로그인한 계정은 90일이다.
- 리프레시 토큰은 쓸 때마다 새로 발급한다. 직전 토큰은 새 토큰이 처음 쓰인 뒤 60초 동안 받아 준다. 새 토큰을 받는 응답이 유실되거나 앱과 위젯이 동시에 토큰을 새로 받아도 계정을 잃지 않는다.
- 60초를 발급 시점부터 세지 않는 이유는, 발급 응답이 유실된 채 앱이 60초 넘게 오프라인이었다가 돌아오면 앱이 가진 유일한 토큰이 거절되어 계정을 잃기 때문이다. 새 토큰이 쓰인 것이 앱이 받았다는 증거다. 재사용이 감지돼도 계정의 토큰을 모두 폐기하지는 않는다. 폐기된 토큰은 거절만 한다.
- 한 부모에서 쓰이지 않은 자식 토큰은 최신 5개까지만 유효하다. 6번째를 발급하면 가장 오래된 것을 지운다.
- 앱은 서버가 `INVALID_REFRESH_TOKEN`(401)으로 거절을 확정할 때만 저장된 토큰을 버린다. 네트워크 오류, 5xx, 시간 초과로는 버리지 않는다. 갱신으로 받은 토큰은 저장에 성공한 뒤에만 요청에 쓴다. 저장에 실패하면 옛 토큰이 새 토큰이 쓰이기 전까지 유효하므로 그대로 쓴다.
- Android에서 로그인하지 않은 채 앱을 지웠다 깔면 익명 계정을 잃는다. 이것은 받아들이고, 설정 화면에 "로그인하면 기기를 바꿔도 이어져요"를 적는다.

### 카카오·Apple 로그인

- **카카오**: 앱이 카카오 SDK로 로그인해 카카오 액세스 토큰을 받고 서버로 보낸다. 서버는 카카오 사용자 정보 API로 회원번호를 확인한다.
- **Apple**: 앱이 받은 identity token(JWT)을 서버가 Apple 공개키로 검증한다.

확인된 계정을 지금 익명 계정에 잇는다. 그 카카오·Apple 계정이 이미 다른 계정에 이어져 있으면 합치기 규칙(#9)을 따른다. **(제안)**

카카오에서는 회원번호만 받는다. 이메일·닉네임 같은 개인정보 동의항목은 사업자 정보가 등록된 비즈 앱만 신청할 수 있지만, 카카오 로그인 자체는 권한 신청 없이 쓸 수 있다는 것이 카카오 데브톡 답변이다. 그래서 사업자 등록이 필요 없다. **(제안)** 카카오 공식 문서로 다시 확인한다.

## 8. 이벤트와 지표

기획 저장소 #4 9장의 이벤트에 알림 이벤트 두 개를 더해 19개가 된다. **(확정)**

| 이벤트 | 함께 보내는 값 | 보려는 것 |
|---|---|---|
| `notif_scheduled` | 날짜, 예약한 알림 종류 목록 | 그날 어떤 알림이 나갈 예정이었는지 |
| `notif_shown` | 알림 종류 (Android만) | Android에서 알림이 실제로 떴는지 |

iOS는 로컬 알림을 띄울 때 앱 코드가 돌지 않아 "떴는지"를 알 수 없다. 대신 알림 시각 뒤 3시간 안에 `routine_checked`가 있는지를 서버에서 계산해 시간대별 알림 효과를 본다. 이 값이 "떴는지"보다 판단에 더 쓸모 있다. **(제안)**

D1·D7·D30 리텐션과 알림 효과는 SQL 쿼리로 본다(기획 저장소 #3, 대시보드는 출시 후).

계정을 삭제하면 그 계정의 이벤트에 있던 `account_id`를 무작위 대체 id 하나로 모두 바꾼다. 어느 계정이었는지 잇는 표는 남기지 않는다. 같은 사람의 이벤트끼리는 묶여 있어 리텐션 코호트가 바뀌지 않고, 누구였는지는 알 수 없다. 개인정보처리방침(#12)에 이 처리를 적는다. **(확정)**

### 수집 규칙

`POST /events`는 Bearer 토큰이 필요하다. 토큰의 계정이 없거나 `deleted`면 401이다. 요청은 두 단계로 거른다. **(제안)**

| 구분 | 경우 | 결과 |
|---|---|---|
| 묶음 전체 | 본문이 1MiB 초과, JSON이 깨짐, `events`가 배열이 아님, 101개 이상, `platform`이 ios·android가 아님, `appVersion`이 비었거나 32자 초과 또는 NUL 문자 포함 | 400 `INVALID_REQUEST`, 아무것도 저장하지 않는다 |
| 이벤트 하나 | `id`가 UUID가 아님, `name`이 `^[a-z][a-z0-9_]{0,63}$`가 아님, `occurredAt`이 오프셋 있는 ISO-8601이 아니거나 2000년 이전, `props`가 객체가 아니거나 NUL 문자를 포함하거나 직렬화 4096바이트 초과 | 그 이벤트만 `rejected`로 세고 나머지는 저장한다 |

- 앱은 2xx와 400을 받으면 보낸 묶음을 큐에서 지운다. 400은 다시 보내도 같은 결과이기 때문이다. 401·5xx·네트워크 오류면 큐에 남긴다.
- 묶음 단위 값은 앱 빌드마다 고정이라 개발 중에 드러난다. 이벤트 하나가 틀렸다고 400을 주면 큐가 영원히 막히므로 그것만 거절한다.
- 이벤트 이름은 목록이 아니라 형식만 본다. 앱이 새 이벤트를 먼저 보내도 서버 배포 없이 쌓인다.
- `occurredAt`이 받은 시각보다 5분 넘게 미래면 받은 시각으로 바꾸고 `local_date`도 맞춘다. 빠른 기기 시계가 미래 코호트를 만들지 않게 한다(6장 동기화의 `sentAt` 보정과는 따로 간다).
- 같은 `id`는 한 행만 남긴다. 묶음 안의 중복도, 동시에 온 같은 묶음도 마찬가지다. 응답의 `duplicates`가 그 수다. DB 오류면 묶음 전체가 롤백되고 5xx가 되므로 다시 보내도 안전하다. 묶음은 `id` 순으로 넣어 겹치는 동시 요청의 교착을 막는다.
- `platform`·`appVersion`은 묶음 단위다. 큐에 업데이트 전 이벤트가 남아 있으면 새 버전으로 기록되는 오차는 받아들인다.

### 리텐션 정의

쿼리는 `server/metrics/retention.sql`이다. 실행 방법은 `server/metrics/README.md`에 있다. **(제안)**

- **코호트**: 계정마다 가장 이른 `first_open`의 `local_date`. 재설치나 합쳐진 계정으로 `first_open`이 여러 번 와도 가장 이른 하나만 쓴다.
- **활동일**: `app_active` 또는 `routine_checked`가 있는 `local_date`. 위젯 체크도 `routine_checked`로 오므로 출처는 보지 않는다.
- **Dn**: 코호트 날짜 + N일에 활동일이 있는 계정 수다. 그날 정확히 센다(N일 안에 한 번이라도가 아니다).
- **확정 시점**: 활동일이 기기 현지 날짜라서, 그 날짜가 모든 시간대에서 끝난 뒤에만 값을 낸다. 가장 늦게 하루가 끝나는 UTC-12 기준 오늘보다 앞선 날짜만 확정이고, 아직이면 null이다(0과 구분한다). 서울 기준으로 잡으면 미주 사용자의 D1이 끝나기 전에 0으로 확정된다. 확정된 값도 나중에 오를 수 있다. 오프라인 기기나 위젯 큐의 이벤트가 늦게 도착해도 원래 `local_date`로 들어가기 때문이다.

### 재설치 합치기와 계정 잠금

로그인 사용자가 앱을 다시 설치하면 새 익명 계정 A2가 `first_open`을 보낸다. A2의 이벤트가 남으면 A2가 하루 만에 이탈한 새 코호트로 잡힌다. 로그인으로 기존 계정 A1에 이어질 때 `EventService.reassignAccount(from, to)`로 A2의 이벤트를 A1로 옮긴다. 그러면 A1의 원래 코호트가 유지된다. 계정 삭제의 무작위 대체 id 교체도 `to`에 무작위 UUID를 넣어 같은 함수를 쓴다. 호출은 계정 삭제·로그인 연결 작업(#9)이 맡는다. **(제안)**

삭제·합치기와 수집이 겹쳐도 이벤트가 옛 계정 id로 새로 생기지 않게 계정 행 잠금으로 순서를 정한다. **(제안)**

- 수집: 계정 행을 `FOR SHARE`로 잠근 뒤 상태를 보고 같은 트랜잭션에서 저장한다. 수집끼리는 서로 막지 않는다.
- 삭제·합치기: 트랜잭션을 열고 그 안에서 `reassignAccount`를 부르고 `from` 계정의 상태를 바꾼다. `reassignAccount`는 옮기기 전에 `from` 계정 행을 `FOR UPDATE`로 잠근다(`AccountService.lockForMove`).
- 동기화 push도 같은 계정 행을 `FOR UPDATE`로 먼저 잡는다(`AccountService.lockForSync`, 6장). 삭제·합치기(#9)와 같은 순서(계정 행 먼저)라 서로 교착하지 않고, push는 삭제·합치기와 한 줄로 선다.
- 진행 중인 수집이 끝난 뒤에 옮기고, 옮긴 뒤 온 수집은 `deleted`를 보고 401이 된다.
- 잠금은 커밋까지 이어져야 뜻이 있으므로 `reassignAccount`·`lockForMove`·`lockIfActive`는 부른 쪽 트랜잭션을 요구한다(`Propagation.MANDATORY`). 트랜잭션 없이 부르면 예외가 난다. 수집은 `EventService.record`가 트랜잭션을 연다.
- `EventService`가 `AccountService`에 의존하므로, `reassignAccount`를 부르는 삭제·합치기 흐름(#9)은 `AccountService`가 아니라 `account.application`의 별도 클래스에 둔다. `AccountService`에 두면 순환 의존이 된다.

### 놓침률

놓침률은 루틴·기록 테이블과 함께 #10에서 만든다. **(확정)**

- 날짜별로 예정된 (루틴, 날짜) 수, 그중 놓친 수, 놓침률(%, 소수 첫째 자리)을 낸다.
- 예정: 루틴 시작일(첫 `effective_from`) 이후이고, 삭제했다면 `deleted_on` 전이며, 그날 유효한 주기(그날 이전 가장 늦은 `effective_from` 행)가 그 요일을 포함하는 날. 주기나 목표를 바꿔도, 루틴을 지워도 지난 날의 예정 여부는 바뀌지 않는다. **(제안)**
- 놓침: 예정인데 기록이 없거나 `count < target_count`. 지운 계정은 뺀다. **(제안)**
- 확정 날짜만 낸다. 리텐션과 같이 UTC-12 기준 오늘보다 앞선 날이다. **(제안)**
- 쿼리는 `server/metrics/miss_rate.sql`이고 사용법은 `server/metrics/README.md`에 있다. 테스트가 같은 파일을 그대로 실행한다.

## 9. 배포와 운영

| 항목 | 방식 **(제안)** |
|---|---|
| 서버 구성 | Docker Compose: Caddy, Spring Boot, Postgres, 백업 컨테이너. 파일은 `deploy/`에 있다 |
| 배포 **(확정)** | `main`에 머지(`dev`→`main`)되면 GitHub Actions가 이미지를 만들어 GHCR에 올리고, 서버에 SSH로 들어가 새 이미지를 받아 다시 띄운다. 수동 실행(`workflow_dispatch`)도 되며 급한 수정은 `dev` 같은 브랜치를 골라 배포할 수 있다. 새 이미지를 받은 뒤 교체 직전에 백업을 한 번 뜨고(실패하면 배포 중단), `docker compose up --wait`로 교체한다. `up`이나 공개 주소 헬스 체크(`/actuator/health`, 최대 2분 재시도)가 실패하면 워크플로가 실패한다. 자동 롤백은 없다. 되돌릴 때는 Actions에서 이전에 성공한 배포 실행을 다시 돌린다(Re-run) |
| HTTPS | Caddy 자동 인증서. 도메인 하나가 필요하다 |
| 백업 | 백업 컨테이너가 매일 04:30(Asia/Seoul) `pg_dump` → `rclone`으로 Cloudflare R2(무료 10GB)에 올리고 14일 보관한다. 배포 직전에도 한 번 뜬다. 복구는 `app`을 멈추고 `docker compose exec backup restore.sh <파일명\|latest>`(DB를 지우고 다시 만든다). 백업·복원 왕복은 CI에서 시험하고, 실제 서버의 복구는 한 달에 한 번 시험한다 |
| 오류 추적 | Sentry 무료 플랜 (앱 크래시, 서버 예외) |
| 살아 있는지 | 무료 업타임 체크(5분 간격) |
| 앱 배포 | iOS는 TestFlight → App Store, Android는 Play Console 비공개 테스트 |

서버를 Docker 이미지로 만들고 데이터는 백업으로 밖에 두는 것은, 호스트가 서버를 회수하거나 정책을 바꿔도 다른 곳으로 몇 분 안에 옮기기 위해서다.

## 10. 호스팅

호스트 한 대에 9장의 Compose 구성을 올린다. 서버 이미지는 amd64·arm64 둘 다 만들어 ARM·x86 어느 호스트로든 옮길 수 있게 한다. **(확정)**

어떤 업체를 쓰는지, 서버 주소와 계정, 운영비는 이 저장소에 쓰지 않는다. 기획 저장소의 호스팅 문서(비공개)에 둔다. 서버에 접속하는 값은 GitHub Actions secrets에 둔다(`CONTRIBUTING.md` 비밀값 관리).

## 검토하고 버린 대안

| 대안 | 버린 이유 |
|---|---|
| TypeScript 하나로 (Expo 앱 + TypeScript 서버) | 앱·서버·웹을 한 언어로 만들고 스토어 심사 없이 앱을 고칠 수 있다. 하지만 서버와 앱을 Kotlin으로 맞추기로 해 고르지 않았다 |
| Ktor 서버 | Spring Boot를 골랐다 |
| Flutter | Dart를 새로 배워야 한다 |
| Supabase 같은 BaaS에 서버를 맡기기 | 서버에서 직접 구현할 것이 거의 남지 않는다 |
| 서버 푸시 알림 | 서버가 멈추면 알림도 멈춘다. 오프라인에서 늦는다. 토큰 관리와 스케줄러가 서버에 생긴다 |
| 동기화: 행 상태 덮어쓰기만 | 오프라인에서 두 기기가 같은 것을 고치면 한쪽이 조용히 사라진다. 바뀐 것만 주고받을 수단도 없다 |
| 동기화: CRDT | 이 앱의 데이터에는 과하다 |

## 다른 문서·이슈에 미치는 영향

- **기능 명세(기획 저장소) 9장**: 이벤트에 `notif_scheduled`, `notif_shown`을 더해 19개로 고친다. 이 문서와 같은 커밋에서 고친다.
- **기획 저장소 #6 프로젝트 구성**: 저장소 하나에 `app/`(KMP), `server/`(Spring Boot), `web/`(약관), `docs/`를 둔다 **(제안)**.
- **#5 알림**: 14일 치만 예약하고 다시 채우는 방식, iOS 위젯 체크 뒤 알림 다시 계산 시험.
- **#9 계정, #10 동기화, #11 지표 수집**: 이 문서 6~8장을 따른다.
- **기획 저장소 #23 출시 준비**: 도메인 구입과 서버 준비를 할 일에 넣는다.

## 아직 모르는 것

- **iOS 위젯에서 로컬 알림을 다시 예약할 수 있는지.** 기능 개발 시작 전에 먼저 시험한다. 안 되면 3장의 대안으로 간다.
- **카카오 로그인에 사업자 등록이 정말 필요 없는지.** 데브톡 답변 기준이다. 카카오 디벨로퍼스 공식 문서로 확인한다.
- **iOS 위젯에서 서버로 바로 올릴 수 있는지.** 위젯의 App Intent에서 네트워크 요청과 키체인 공유가 실행 시간 안에 끝나는지 기능 개발 시작 전에 알림 재예약과 함께 시험한다.
- **위젯과 앱이 같은 SQLite 파일을 동시에 쓸 때 문제가 없는지.** WAL 모드와 짧은 쓰기로 버틸 것으로 보지만 시험이 필요하다.
- **Compose Multiplatform iOS 화면의 완성도.** 정식(Stable)이지만, 텍스트 입력처럼 iOS다운 동작이 필요한 화면(온보딩 한 줄 입력)에서 어색할 수 있다. 1.11에서 iOS 네이티브 텍스트 입력이 선택 기능으로 들어왔다.

## 출처

- Compose Multiplatform iOS Stable: https://blog.jetbrains.com/kotlin/2025/05/compose-multiplatform-1-8-0-released-compose-multiplatform-for-ios-is-stable-and-production-ready/ , 1.11: https://blog.jetbrains.com/kotlin/2026/05/compose-multiplatform-1-11-0
- 카카오 로그인 동의항목: https://devtalk.kakao.com/t/topic/138132 , https://devtalk.kakao.com/t/topic/149739
- iOS 로컬 알림 64개 제한: https://developer.apple.com/forums/thread/860039 , 위젯에서 알림 지우기 사례: https://developer.apple.com/forums/thread/737916
