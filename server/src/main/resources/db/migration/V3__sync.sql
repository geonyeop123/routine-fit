create table routine (
    id uuid primary key,                       -- 앱이 만든 UUID. push 멱등 키
    account_id uuid not null references account (id),
    name text not null,
    target_count int not null check (target_count between 1 and 20),
    short_name text null,                      -- 위젯 등에 쓰는 짧은 이름. 없으면 null
    original_name text null,                   -- 간소화 전 이름. 간소화하지 않았으면 null
    original_schedule jsonb null,              -- 간소화 전 일정. 간소화하지 않았으면 null
    original_target_count int null check (original_target_count between 1 and 20), -- 간소화 전 목표 횟수
    completion_method text not null check (completion_method in ('manual')), -- 완료 방식. 지금은 직접 체크만 있다
    deleted boolean not null,                  -- 삭제 표시. 행은 남겨 다른 기기가 pull로 삭제를 안다
    deleted_on date null,                      -- 삭제한 날(기기 현지). deleted와 함께 있거나 함께 없다
    version bigint not null,                   -- 이 행을 마지막으로 바꾼 push의 계정 sync_version. pull 커서
    client_updated_at timestamptz not null,    -- 기기가 바꾼 시각. 충돌 때 늦은 쪽이 이긴다
    updated_at timestamptz not null,           -- 서버가 저장한 시각
    check (deleted = (deleted_on is not null))
);
-- pull이 계정별로 version 커서 뒤의 행을 순서대로 읽는다
create index routine_account_version_idx on routine (account_id, version);

create table routine_schedule (
    routine_id uuid not null references routine (id),
    effective_from date not null,              -- 이 일정이 적용되기 시작하는 날(기기 현지)
    account_id uuid not null,                  -- 외래 키 아님: pull·지표 조회용으로 복사해 둔 값. 소유는 routine을 거친다. 계정 삭제·합치기 때 처리는 #9가 정한다
    schedule jsonb not null,                   -- 요일별 일정
    version bigint not null,                   -- 마지막으로 바꾼 push의 계정 sync_version. pull 커서
    client_updated_at timestamptz not null,    -- 기기가 바꾼 시각. 충돌 때 늦은 쪽이 이긴다
    updated_at timestamptz not null,           -- 서버가 저장한 시각
    primary key (routine_id, effective_from)
);
-- pull이 계정별로 version 커서 뒤의 행을 순서대로 읽는다
create index routine_schedule_account_version_idx on routine_schedule (account_id, version);

create table day_record (
    account_id uuid not null,                  -- 외래 키 아님: routine_schedule.account_id와 같은 이유로 복사해 둔 값
    routine_id uuid not null references routine (id),
    date date not null,                        -- 기록 날짜(기기 현지)
    target_count int not null check (target_count between 1 and 20), -- 그날 기록 당시 목표 횟수
    count int not null check (count between 0 and 20), -- 그날 한 횟수
    version bigint not null,                   -- 마지막으로 바꾼 push의 계정 sync_version. pull 커서
    client_updated_at timestamptz not null,    -- 기기가 바꾼 시각. 충돌 때 늦은 쪽이 이긴다
    updated_at timestamptz not null,           -- 서버가 저장한 시각
    primary key (account_id, routine_id, date)
);
-- pull이 계정별로 version 커서 뒤의 행을 순서대로 읽는다
create index day_record_account_version_idx on day_record (account_id, version);
