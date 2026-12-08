create table event (
    id uuid primary key,             -- 앱이 만든 UUIDv7. 중복 제거 키
    account_id uuid not null,        -- 외래 키 아님: 계정 삭제 때 무작위 대체 id로 바뀐다(아키텍처 8장)
    name text not null,
    props jsonb not null,
    occurred_at timestamptz not null,
    local_date date not null,        -- 기기 현지 날짜. 리텐션 활동일 계산에 쓴다
    received_at timestamptz not null,
    platform text not null check (platform in ('ios', 'android')),
    app_version text not null
);
-- 리텐션 활동일 CTE(name으로 거른 계정·현지 날짜)
create index event_name_account_date_idx on event (name, account_id, local_date);
-- 리텐션 코호트 CTE(first_open을 계정마다 occurred_at·id 순으로 골라 가장 이른 하나)
create index event_name_account_occurred_idx on event (name, account_id, occurred_at, id);
-- 계정 삭제·합치기가 이벤트를 옮기는 reassignAccount(account_id로 찾아 바꾼다)
create index event_account_id_idx on event (account_id);
