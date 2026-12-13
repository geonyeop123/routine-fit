-- 날짜별 놓침률. 매개변수 없이 psql -f 로 돈다.
-- 예정: 루틴 시작(첫 effective_from) 이후, 지운 날(deleted_on) 전, 그날 유효한 주기(그날 이전 가장 늦은 effective_from)가 그 요일을 포함.
-- 놓침: 예정인데 기록이 없거나 count < target_count. 지운 계정은 뺀다.
-- 확정 날짜만: UTC-12(Etc/GMT+12, POSIX 표기라 부호가 뒤집힘)의 오늘보다 앞선 날(retention.sql과 같은 기준).
with today as (
    select (now() at time zone 'Etc/GMT+12')::date as d
),
routine_start as (
    select routine_id, min(effective_from) as start_date
    from routine_schedule
    group by routine_id
),
candidate as (
    select r.id as routine_id, r.account_id, g.day::date as day
    from routine r
    join account a on a.id = r.account_id and a.status <> 'deleted'
    join routine_start rs on rs.routine_id = r.id
    cross join today t
    cross join lateral generate_series(rs.start_date, least(t.d - 1, r.deleted_on - 1), interval '1 day') as g(day)
),
scheduled as (
    select c.routine_id, c.account_id, c.day
    from candidate c
    cross join lateral (
        select s.schedule
        from routine_schedule s
        where s.routine_id = c.routine_id and s.effective_from <= c.day
        order by s.effective_from desc
        limit 1
    ) cur
    where cur.schedule -> 'days' @> to_jsonb(extract(isodow from c.day)::int)
)
select
    sc.day as date,
    count(*) as scheduled,
    count(*) filter (where dr.count is null or dr.count < dr.target_count) as missed,
    round(100.0 * count(*) filter (where dr.count is null or dr.count < dr.target_count) / count(*), 1) as miss_rate
from scheduled sc
left join day_record dr on dr.account_id = sc.account_id and dr.routine_id = sc.routine_id and dr.date = sc.day
group by sc.day
order by sc.day;
