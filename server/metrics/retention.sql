-- D1·D7·D30 리텐션(코호트 날짜별). 매개변수 없이 psql -f 로 돈다.
-- 코호트: 계정마다 가장 이른 first_open의 local_date. first_open이 여러 번 와도(재설치, 합쳐진 계정) 하나만 쓴다.
-- 활동일: app_active 또는 routine_checked가 있는 local_date. 위젯 체크도 routine_checked로 오므로 출처는 보지 않는다.
-- Dn 유지: 코호트 날짜 + N일에 활동일이 있는 계정 수(그날 정확히).
-- 확정 조건: 활동일은 기기 현지 날짜라서, 코호트 + N일이 지구 어디서나 끝났을 때만 값을 낸다. 아니면 그 Dn의 dN_users·dN_rate 칸이 null이다(users는 늘 값이 있다).
-- Etc/GMT+12는 POSIX 표기라 부호가 뒤집혀 UTC-12(가장 늦게 하루가 끝나는 시간대)다.
-- 그 시간대의 오늘보다 앞선 날짜는 모든 시간대에서 끝났다. 서울 기준으로 잡으면 미주 사용자의 D1이 끝나기 전에 0으로 확정된다.
with today as (
    select (now() at time zone 'Etc/GMT+12')::date as d
),
cohort as (
    select distinct on (account_id) account_id, local_date as cohort_date
    from event
    where name = 'first_open'
    order by account_id, occurred_at, id
),
active as (
    select distinct account_id, local_date
    from event
    where name in ('app_active', 'routine_checked')
)
select
    c.cohort_date,
    count(*) as users,
    case when c.cohort_date + 1 < t.d then count(a1.account_id) end as d1_users,
    case when c.cohort_date + 1 < t.d then round(100.0 * count(a1.account_id) / count(*), 1) end as d1_rate,
    case when c.cohort_date + 7 < t.d then count(a7.account_id) end as d7_users,
    case when c.cohort_date + 7 < t.d then round(100.0 * count(a7.account_id) / count(*), 1) end as d7_rate,
    case when c.cohort_date + 30 < t.d then count(a30.account_id) end as d30_users,
    case when c.cohort_date + 30 < t.d then round(100.0 * count(a30.account_id) / count(*), 1) end as d30_rate
from cohort c
cross join today t
left join active a1 on a1.account_id = c.account_id and a1.local_date = c.cohort_date + 1
left join active a7 on a7.account_id = c.account_id and a7.local_date = c.cohort_date + 7
left join active a30 on a30.account_id = c.account_id and a30.local_date = c.cohort_date + 30
group by c.cohort_date, t.d
order by c.cohort_date;
