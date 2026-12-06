# ADR-0011: Identity data model

- **Status:** Accepted
- **Date:** 2026-12-06

## Context

Slice 1 needs tables for accounts, sessions, tokens, security events and the outbox. Schema is hard to change later.

## Decision

All tables follow ADR-0006: UUIDv7 keys, plural names, `timestamptz`, and `version`, `created_at`, `updated_at` on mutable rows.

| Table | Purpose | Key fields |
| --- | --- | --- |
| `users` | The spec's `user`, renamed because `user` is reserved in Postgres | `email` (stored lowercase, unique index), `password_hash`, `email_verified_at`, `locked_until` |
| `auth_session` | One signed-in device | As in the spec |
| `refresh_token` | Rotating refresh tokens | session, `family_id`, `parent_id`, `token_hash`, `used_at`, `revoked_at` |
| `auth_token` | Email verification and password reset links | `purpose`, `token_hash`, user, `expires_at`, `used_at` |
| `auth_event` | Security events | Stores IPs; rows are deleted after 90 days |
| `outbox_event` | Outbox (ADR-0010) | aggregate, type, payload, `attempts`, `next_attempt_at`, `published_at`, `dead` |

Each table is created in the migration of the feature that first needs it. PR order: sign-up and verification first (ADR-0014).

## Options considered

| Option | For | Against |
| --- | --- | --- |
| One `auth_token` table (chosen) / one table per purpose | One expiry and single-use mechanism | Purpose must be checked on every use |
| `users` (chosen) / quoted `"user"` | No quoting bugs | Differs from the spec name |
| Tables per feature migration (chosen) / all Slice 1 tables up front | Matches ADR-0006; no unused schema | Several migrations |

## Consequences

- `auth_event` holds personal data (IPs). The 90-day deletion needs a scheduled job; its mechanism is not yet decided.
- `locked_until` is used only for the hard lock in ADR-0015.
- The spec's data model is updated to match.
