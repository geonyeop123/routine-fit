# 지표 쿼리

대시보드 없이 psql로 지표를 본다. 리텐션 쿼리는 `event` 표만, 놓침률 쿼리는 루틴·기록 표를 읽는다. 테스트가 같은 파일을 그대로 실행해 고정한다(`RetentionQueryTest`, 놓침률은 `MissRateQueryTest`).

## 리텐션 (`retention.sql`)

- 코호트: 계정마다 가장 이른 `first_open`의 현지 날짜. 같은 계정의 두 번째 `first_open`은 새 코호트를 만들지 않는다.
- 활동일: `app_active` 또는 `routine_checked`가 있는 현지 날짜(위젯 체크 포함).
- Dn: 코호트 날짜 + N일에 활동일이 있는 계정 수와 비율(%, 소수 첫째 자리). D1·D7·D30을 낸다.
- 아직 끝나지 않았을 수 있는 날의 칸은 0이 아니라 `null`이다. 가장 늦게 끝나는 시간대(UTC-12)의 오늘보다 앞선 날짜만 확정한다.
- 확정된 Dn 값도 나중에 오를 수 있다. 오프라인 기기나 위젯 큐의 이벤트가 늦게 도착해도 원래 현지 날짜로 들어가기 때문이다.

## 놓침률 (`miss_rate.sql`)

- 날짜별 한 줄: `date`, `scheduled`(예정된 루틴 수), `missed`(놓친 수), `miss_rate`(%, 소수 첫째 자리).
- 예정: 루틴 시작일(첫 `effective_from`) 이후, 삭제했다면 `deleted_on` 전, 그날 유효한 주기(그날 이전 가장 늦은 `effective_from` 행)가 그 요일을 포함하는 (루틴, 날짜). 주기·목표를 바꾸거나 루틴을 지워도 지난 날의 값은 바뀌지 않는다.
- 놓침: 예정인데 `day_record`가 없거나 `count < target_count`. 삭제된 계정은 뺀다.
- 확정 날짜만 낸다. 리텐션과 같이 UTC-12 기준 오늘보다 앞선 날이다.
- 기록이 늦게 올라오면(오프라인 기기) 확정된 날의 값도 나중에 내려갈 수 있다.

## 실행

로컬 개발 DB:

```sh
psql -h localhost -U routinefit routinefit -f server/metrics/retention.sql
psql -h localhost -U routinefit routinefit -f server/metrics/miss_rate.sql
```

서버(compose의 `postgres` 서비스. 사용자와 DB 이름은 환경에 맞게 채운다):

```sh
docker compose exec -T postgres psql -U <사용자> <DB> < server/metrics/retention.sql
docker compose exec -T postgres psql -U <사용자> <DB> < server/metrics/miss_rate.sql
```
