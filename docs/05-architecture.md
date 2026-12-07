# 아키텍처 설계

- 관련 이슈: 기획 저장소 #5 아키텍처 설계 (선행: 기획 저장소 #3 MVP 범위 및 로드맵, 기획 저장소 #4 기능 명세)
- 상태: 초안
- 표기: **(확정)** 은 사용자가 정한 것, **(제안)** 은 이 문서가 정한 것이라 고칠 수 있다.

## 결정

| 항목 | 결정 |
|---|---|
| 앱 | Kotlin Multiplatform + Compose Multiplatform. 위젯만 iOS는 SwiftUI, Android는 Glance **(확정)** |
| 서버 | Spring Boot + Kotlin, Postgres **(확정)** |
| 호스팅 | Oracle Cloud를 종량제로 전환해 Always Free ARM 서버를 받는다. 못 받으면 AWS Lightsail 서울 2GB(월 1~2만 원) **(확정)** |
| 데이터베이스 | 서버와 같은 기기에 Docker로 Postgres를 두고, 매일 외부 저장소로 백업 **(확정)** |
| 알림 | 모두 기기 안의 로컬 알림. 서버 푸시는 MVP에 없다 **(확정)** |
| 동기화 | 사용자별 버전 번호를 쓰는 커서 방식, 충돌은 항목 단위로 나중 수정이 이긴다 **(확정)** |
| 인증 | 첫 실행 때 익명 계정, 카카오·Apple 로그인은 그 계정에 잇는다. 카카오는 회원번호만 쓰므로 사업자 등록 없이 된다 **(제안)** |

## 목적과 제약

서버와 앱을 Kotlin 한 언어로 만든다. 서버는 Spring Boot + Kotlin, 앱은 Kotlin Multiplatform이다. **(확정)**

앱은 Kotlin 하나로 iOS와 Android를 함께 만든다. 서버 프레임워크는 Spring이다.

일정은 기획 저장소 #3을 따른다. 호스팅은 무료 티어 위주로 하되, 무료 서버를 못 받으면 월 1~2만 원까지 쓴다. **(확정)**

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
| 약관 웹 | 정적 HTML, Cloudflare Pages나 GitHub Pages **(제안)** | 관리자 대시보드는 출시 후에 정한다 |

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
약관 웹: 정적 페이지 (Cloudflare Pages 등)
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
| 동기화 | `POST /sync/push`, `GET /sync/pull?since={version}` | 6장 |
| 이벤트 | `POST /events` (배열) | 8장 |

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
| `routine` | `id`(앱이 만든 UUIDv7), `account_id`, `name`, `schedule`(jsonb), `slot`, `exact_time`, `source`, `recommend_id`, `short_name`, `original_name`, `original_schedule`, `completion_method`, `deleted`, `version`, `client_updated_at` | `schedule`은 `{"type":"weekdays","days":[1,3,5]}`. 이후의 주 N일은 `type`만 늘린다 |
| `routine_schedule` | `routine_id`, `schedule`(jsonb), `effective_from`, `version`, `client_updated_at` | 주기를 바꿀 때마다 한 행. 그날의 예정 여부는 그날 유효한 주기로 계산한다 |
| `day_record` | `account_id`, `date`, `routine_id`, `done`, `version`, `client_updated_at` | 체크하거나 풀 때만 행이 생긴다. 놓친 날은 행이 없다 |
| `streak_ticket` | `account_id`, `week_start`(월요일), `used_date`, `version`, `client_updated_at` | (account_id, week_start) 유일. 한 주에 한 행 |
| `routine_state` | `routine_id`, `simplify_declined_until`, `simplified_at`, `version`, `client_updated_at` | 간소화 거절·적용 상태. 놓친 횟수는 기록에서 다시 계산한다 |
| `event` | `id`, `account_id`, `name`, `props`(jsonb), `occurred_at`, `received_at`, `platform`, `app_version` | 계정 삭제 때 `account_id`를 무작위 대체 id로 바꾼다(8장) |

## 6. 동기화

버전 커서 방식을 쓴다. **(확정)**

1. 서버는 계정마다 `sync_version`을 하나 갖고, 행이 바뀔 때마다 1 올려 그 행의 `version`에 적는다.
2. 앱은 "마지막으로 받은 버전"을 기억한다. `GET /sync/pull?since=120`은 버전 120보다 큰 행만 돌려준다.
3. 앱은 바뀐 행을 `POST /sync/push`로 보낸다. 행마다 앱이 고친 시각(`client_updated_at`)이 들어간다.
4. 서버는 행 단위로 비교해 `client_updated_at`이 더 늦은 쪽을 남긴다. 진 쪽은 버리고, 다음 pull에서 앱이 이긴 값을 받는다.
5. 삭제는 행을 지우지 않고 `deleted`로 표시한다.

"그날 예정이던 루틴과 완료 여부"(기획 저장소 #4 7장)는 행으로 미리 만들지 않고 계산한다. 그날 예정 여부는 `routine_schedule`에서 그날 유효한 주기로, 완료 여부는 `day_record`로 정한다. 행이 없으면 놓친 것이다. 앱을 열지 않은 날의 행을 누가 채울지, 기기 둘이 같은 날을 다르게 채우면 어떻게 할지를 따질 필요가 없어진다. 루틴을 지워도 주기 이력은 남겨 지난 기록을 계산할 수 있게 한다. **(제안)**

황금티켓은 주마다 한 행(`streak_ticket`)이다. 기기 둘이 같은 주의 서로 다른 날에 티켓을 자동으로 써도 같은 행을 고치는 것이라, 나중 수정이 이기고 한 주에 한 장만 남는다. 진 기기는 다음 pull에서 그 주의 사용일을 바꾼다. **(제안)**

이 앱의 데이터는 충돌이 드물다. 체크 기록은 (루틴, 날짜)마다 완료 여부 하나라서, 두 기기가 같은 날 같은 루틴을 다르게 체크한 경우만 부딪힌다. 루틴 이름을 두 기기에서 오프라인으로 동시에 고치는 경우는 나중 수정이 이긴다. 이 정도 손실은 받아들인다. **(제안)**

기기 시계가 틀리면 `client_updated_at` 비교가 어긋난다. 서버가 받은 시각보다 5분 넘게 미래인 값은 서버 시각으로 바꾼다. **(제안)**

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

## 9. 배포와 운영

| 항목 | 방식 **(제안)** |
|---|---|
| 서버 구성 | Docker Compose: Caddy, Spring Boot, Postgres, 백업 컨테이너. 파일은 `deploy/`에 있다 |
| 배포 **(확정)** | `main`에 머지(`dev`→`main`)되면 GitHub Actions가 이미지를 만들어 GHCR에 올리고, 서버에 SSH로 들어가 새 이미지를 받아 다시 띄운다. 수동 실행(`workflow_dispatch`)도 되며 급한 수정은 `dev` 같은 브랜치를 골라 배포할 수 있다. 새 이미지를 받은 뒤 교체 직전에 백업을 한 번 뜨고(실패하면 배포 중단), `docker compose up --wait`로 교체한다. `up`이나 공개 주소 헬스 체크(`/actuator/health`, 최대 2분 재시도)가 실패하면 워크플로가 실패한다. 자동 롤백은 없다. 되돌릴 때는 Actions에서 이전에 성공한 배포 실행을 다시 돌린다(Re-run) |
| HTTPS | Caddy 자동 인증서. 도메인 하나가 필요하다(연 1~2만 원) |
| 백업 | 백업 컨테이너가 매일 04:30(Asia/Seoul) `pg_dump` → `rclone`으로 Cloudflare R2(무료 10GB)에 올리고 14일 보관한다. 배포 직전에도 한 번 뜬다. 복구는 `app`을 멈추고 `docker compose exec backup restore.sh <파일명\|latest>`(DB를 지우고 다시 만든다). 백업·복원 왕복은 CI에서 시험하고, 실제 서버의 복구는 한 달에 한 번 시험한다 |
| 오류 추적 | Sentry 무료 플랜 (앱 크래시, 서버 예외) |
| 살아 있는지 | 무료 업타임 체크(5분 간격) |
| 앱 배포 | iOS는 TestFlight → App Store, Android는 Play Console 비공개 테스트 |

서버를 Docker 이미지로 만들고 데이터는 백업으로 밖에 두는 것은, Oracle이 서버를 회수하거나 정책을 바꿔도 다른 곳으로 몇 분 안에 옮기기 위해서다.

## 10. 호스팅

**(확정)** 아래 순서로 간다.

1. 사용자가 Oracle Cloud 계정을 종량제(Pay As You Go)로 전환하고, 예산 알림을 1달러로 건다.
2. 춘천·서울 리전에서 Always Free ARM 서버(2코어·12GB 이하)를 받는다.
3. 정해 둔 기한까지 못 받으면 AWS Lightsail 서울 2GB로 간다. 기한은 기획 저장소에서 관리한다.

Oracle 무료 티어는 2026년에 ARM 한도를 4코어·24GB에서 2코어·12GB로 줄였다는 보도가 있다. 공식 문서에는 아직 예전 값이 남아 있어 콘솔에서 확인한다. 7일 동안 CPU 95퍼센타일이 20% 미만이면 회수될 수 있다. 종량제 계정이 이 회수에서 빠지는지는 공식 문구를 찾지 못했다. 사용자가 예전에 Oracle을 시도했을 때는 무료 서버 재고가 없어 실패했다.

| 후보 | 월 비용 | 결과 |
|---|---|---|
| Oracle Always Free (종량제 전환) | 0원 | 1순위 |
| AWS Lightsail 서울 2GB | 약 $10~12 (현재가 확인 필요) | 2순위. 정액제, 스냅샷 백업 |
| Vultr 서울 2GB | 약 $10~15 (비교 사이트 기준) | 예비 |
| Hetzner | 약 €6 | 버림. ARM은 유럽만 있어 한국에서 응답이 느리다 |
| Render 무료 | 0원 | 버림. 쓰지 않으면 잠들어 Spring Boot가 다시 켜질 때 첫 요청이 오래 걸린다 |
| Fly.io, Railway | - | 버림. 새 계정에 상시 무료 티어가 없다 |
| Neon·Supabase 무료 Postgres | 0원 | 버림. Neon은 서울 리전을 확인 못 했고 컴퓨팅 월 100시간 한도가 있다. Supabase 무료는 일주일간 활동이 적으면 멈춘다 |

## 11. 운영비

| 항목 | 비용 |
|---|---|
| 서버 | 0원 (Oracle) 또는 월 약 1.5만 원 (Lightsail) |
| 도메인 | 연 1~2만 원 |
| Apple Developer Program | 연 $99 |
| Google Play 개발자 등록 | 1회 $25 |
| 백업(R2), Sentry, 업타임 체크, 약관 웹 호스팅 | 무료 한도 안 |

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
- **기획 저장소 #23 출시 준비**: 도메인 구입, Oracle 종량제 전환을 할 일에 넣는다.

## 아직 모르는 것

- **iOS 위젯에서 로컬 알림을 다시 예약할 수 있는지.** 기능 개발 시작 전에 먼저 시험한다. 안 되면 3장의 대안으로 간다.
- **Oracle 무료 서버를 받을 수 있는지.** 정해 둔 기한까지 결과를 보고 Lightsail로 넘어갈지 정한다.
- **Lightsail 서울 2GB의 현재 가격.** 예전 공식가는 $10였다. 결제 전에 요금 페이지에서 확인한다.
- **2GB 메모리에서 Spring Boot와 Postgres가 함께 버티는지.** Lightsail로 가게 되면 JVM 힙을 512MB 안팎으로 묶고 시작한다. 모자라면 4GB로 올린다(월 비용이 두 배 가까이 된다).
- **카카오 로그인에 사업자 등록이 정말 필요 없는지.** 데브톡 답변 기준이다. 카카오 디벨로퍼스 공식 문서로 확인한다.
- **iOS 위젯에서 서버로 바로 올릴 수 있는지.** 위젯의 App Intent에서 네트워크 요청과 키체인 공유가 실행 시간 안에 끝나는지 기능 개발 시작 전에 알림 재예약과 함께 시험한다.
- **위젯과 앱이 같은 SQLite 파일을 동시에 쓸 때 문제가 없는지.** WAL 모드와 짧은 쓰기로 버틸 것으로 보지만 시험이 필요하다.
- **Compose Multiplatform iOS 화면의 완성도.** 정식(Stable)이지만, 텍스트 입력처럼 iOS다운 동작이 필요한 화면(온보딩 한 줄 입력)에서 어색할 수 있다. 1.11에서 iOS 네이티브 텍스트 입력이 선택 기능으로 들어왔다.

## 출처

- Compose Multiplatform iOS Stable: https://blog.jetbrains.com/kotlin/2025/05/compose-multiplatform-1-8-0-released-compose-multiplatform-for-ios-is-stable-and-production-ready/ , 1.11: https://blog.jetbrains.com/kotlin/2026/05/compose-multiplatform-1-11-0
- Oracle Always Free: https://docs.oracle.com/iaas/Content/FreeTier/resourceref.htm , 한도 축소 보도: https://infoq.com/news/2026/07/oracle-cloud-free-tier-limits/ , https://www.linuxtoday.com/blog/oracle-quietly-cuts-free-tier-ampere-a1-resources-in-half/
- Lightsail: https://aws.amazon.com/ko/lightsail/pricing/ , https://aws.amazon.com/ko/blogs/korea/amazon-lightsail-update-more-instance-sizes-and-price-reductions
- Vultr 서울: https://valebyte.com/en/vps/south-korea/?provider=vultr
- Hetzner: https://www.bitdoze.com/hetzner-cloud-cost-optimized-plans/
- 무료 호스팅 비교: https://flaviocopes.com/hosting-free-tiers/ , https://agentdeals.dev/hosting-free-tier-comparison-2026
- Neon: https://neon.com/faqs/free-plan-limits-and-quotas , Supabase: https://supabase.com/kb/faqs/platform/free-project-pausing
- 카카오 로그인 동의항목: https://devtalk.kakao.com/t/topic/138132 , https://devtalk.kakao.com/t/topic/149739
- iOS 로컬 알림 64개 제한: https://developer.apple.com/forums/thread/860039 , 위젯에서 알림 지우기 사례: https://developer.apple.com/forums/thread/737916
