-- Slice 1, step 1: accounts, email tokens, security events and the outbox (ADR-0010, ADR-0011).

create table users (
    id                uuid primary key,
    email             text        not null,
    password_hash     text        not null,
    email_verified_at timestamptz,
    locked_until      timestamptz,
    version           bigint      not null default 0,
    created_at        timestamptz not null default now(),
    updated_at        timestamptz not null default now(),
    constraint users_email_lowercase check (email = lower(email)),
    constraint users_email_length check (char_length(email) between 3 and 254)
);
create unique index users_email_key on users (email);

create table auth_tokens (
    id         uuid primary key,
    user_id    uuid        not null references users (id) on delete cascade,
    purpose    text        not null check (purpose in ('EMAIL_VERIFICATION', 'PASSWORD_RESET')),
    token_hash text        not null,
    expires_at timestamptz not null,
    used_at    timestamptz,
    version    bigint      not null default 0,
    created_at timestamptz not null default now(),
    updated_at timestamptz not null default now()
);
create unique index auth_tokens_token_hash_key on auth_tokens (token_hash);
create index auth_tokens_open_idx on auth_tokens (user_id, purpose) where used_at is null;

create table auth_events (
    id         uuid primary key,
    user_id    uuid references users (id) on delete set null,
    type       text        not null,
    ip         text,
    user_agent text,
    created_at timestamptz not null default now()
);
create index auth_events_created_idx on auth_events (created_at);

create table outbox_events (
    id              uuid primary key,
    aggregate       text        not null,
    aggregate_id    uuid        not null,
    type            text        not null,
    payload         jsonb       not null default '{}'::jsonb,
    attempts        integer     not null default 0,
    next_attempt_at timestamptz not null default now(),
    published_at    timestamptz,
    dead_at         timestamptz,
    last_error      text,
    created_at      timestamptz not null default now()
);
create index outbox_events_due_idx on outbox_events (next_attempt_at)
    where published_at is null and dead_at is null;
create index outbox_events_aggregate_idx on outbox_events (aggregate_id, type, created_at);
