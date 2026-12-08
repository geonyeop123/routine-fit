create table account (
    id uuid primary key,
    status text not null check (status in ('anonymous', 'linked', 'deleted')),
    sync_version bigint not null default 0,
    created_at timestamptz not null
);

-- seq는 발급 순서다. 같은 시각에 발급된 자식끼리도 오래된 순을 정한다.
-- parent_id는 외래 키가 아니다. 폐기된 부모 행은 자식과 상관없이 지운다.
create table refresh_token (
    id uuid primary key,
    seq bigint generated always as identity,
    account_id uuid not null references account (id),
    parent_id uuid null,
    token_hash text not null unique,
    created_at timestamptz not null,
    expires_at timestamptz null,
    used_at timestamptz null,
    retire_at timestamptz null
);

create index refresh_token_account_id_idx on refresh_token (account_id);
create index refresh_token_parent_id_idx on refresh_token (parent_id);
