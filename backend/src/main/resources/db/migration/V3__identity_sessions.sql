-- Slice 1, step 2: signed-in devices and rotating refresh tokens (ADR-0011, ADR-0012, ADR-0018).

create table auth_sessions (
    id           uuid primary key,
    user_id      uuid        not null references users (id) on delete cascade,
    device_label text        not null,
    ip           text,
    user_agent   text,
    last_seen_at timestamptz not null default now(),
    revoked_at   timestamptz,
    version      bigint      not null default 0,
    created_at   timestamptz not null default now(),
    updated_at   timestamptz not null default now()
);
create index auth_sessions_active_idx on auth_sessions (user_id) where revoked_at is null;

create table refresh_tokens (
    id         uuid primary key,
    session_id uuid        not null references auth_sessions (id) on delete cascade,
    family_id  uuid        not null,
    parent_id  uuid references refresh_tokens (id) on delete set null,
    token_hash text        not null,
    expires_at timestamptz not null,
    used_at    timestamptz,
    revoked_at timestamptz,
    version    bigint      not null default 0,
    created_at timestamptz not null default now(),
    updated_at timestamptz not null default now()
);
create unique index refresh_tokens_token_hash_key on refresh_tokens (token_hash);
create index refresh_tokens_session_idx on refresh_tokens (session_id);
create index refresh_tokens_family_idx on refresh_tokens (family_id);
