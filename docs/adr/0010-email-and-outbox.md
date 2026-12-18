# ADR-0010: Email delivery and the transactional outbox

- **Status:** Accepted
- **Date:** 2026-12-06

## Context

Sign-up, verification and password reset send email. Email is slow and can fail, so it must not run inside the request. The spec's Jobs row assumed Redis Streams for all background work. On the Upstash free plan (500,000 commands a month) that is too costly for email.

## Decision

- Email is sent over SMTP with the Spring Boot mail starter, so the provider can be swapped by configuration.
- Local dev uses Mailpit as a Compose service. Its web inbox shows sent mail.
- The demo provider is chosen before the demo needs email: Brevo or Resend free tier. Both need sender or domain verification. SPF, DKIM and DMARC matter for delivery.
- Email and other slow work go through a transactional outbox in Postgres. An `outbox_event` row is written in the same transaction as the change.
- A poller claims rows with `FOR UPDATE SKIP LOCKED`, retries with exponential backoff, and dead-letters a row after a maximum number of attempts.
- There are no Redis Streams for email now. Redis Streams were planned to return in Slice 4 for AI jobs. ADR-0028 removes the AI jobs; whether Redis Streams are still needed is its open decision (e).
- Outbox rows hold only ids and a type, never a live secret. The worker creates the verification or reset token (storing only its hash), renders and sends the email. A retry issues a new token and invalidates the previous one.
- Verification and reset tokens expire after 30 minutes.

## Options considered

| Option | For | Against |
| --- | --- | --- |
| Postgres outbox with `SKIP LOCKED` (chosen) | No Redis commands; atomic with the change; simple | Polling load on Postgres |
| Redis Streams consumer | Matches the original spec | A blocking consumer polling every 5 s uses about 500,000 Upstash commands a month, the whole free allowance |
| Send inline in the request | Simplest | Slow requests; lost email on failure; no retry |
| Provider HTTP API instead of SMTP | Richer features | Locks us to one provider |
| Tokens stored in the outbox payload | Simpler worker | A live secret sits in a table and in retries |

## Consequences

- Email can be delayed by retries, and sits unsent while the free service sleeps (ADR-0009).
- Settings in code: poll every 5 seconds, 50 events per poll, 8 attempts, backoff of 10 seconds doubling to a cap of 1 hour. The choice between Brevo and Resend is still open and is needed before the demo can send email.
- The owner has no domain yet, which limits sender verification and deliverability.
- Upstash free-plan support for Streams, pub/sub and Lua is not confirmed. Check it before Slice 2 (LiveRoles) and Slice 4.
- How dead-lettered rows are surfaced is not yet decided. Delivery is at-least-once, so a crash after sending can send an email twice.
- At most one email of each kind is queued per account every 5 minutes, so sign-up cannot flood an inbox.
