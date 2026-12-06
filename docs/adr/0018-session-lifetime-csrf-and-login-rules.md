# ADR-0018: Session lifetime, CSRF header and login rules

- **Status:** Accepted
- **Date:** 2026-12-06

## Context

ADR-0012 and ADR-0014 left three details open for the login step: how long a session lasts, which header and Origin rules protect cookie endpoints, and what happens when an unverified user logs in.

## Decision

**Session lifetime.** The refresh token lives 30 days from the moment it is issued. Every successful refresh rotates it and starts a new 30 days, so an active device stays signed in and a device unused for 30 days is signed out. There is no hard cap on total session age. This replaces the "14 days absolute" line in ADR-0012.

**CSRF on cookie endpoints** (login, refresh, logout):

- The request must carry the header `X-DevPath-CSRF: 1`.
- The request must carry an `Origin` header that matches an allowed origin. A missing `Origin` is rejected.
- The allowed origin is the one in `DEVPATH_PUBLIC_BASE_URL`. In dev, the Vite dev-server origin is added through configuration.
- Failure answers 403 in the standard error format.

**Unverified accounts.** Login for an unverified account answers with the same generic "invalid email or password" error as a wrong password, and the same timing. It does not reveal that the account exists. No email is sent from the login path.

## Options considered

| Option | For | Against |
| --- | --- | --- |
| 30 days, renewed on use (chosen) | Fewer forced logins; stale devices expire | A stolen but active session never expires on its own |
| 7 days | Smaller theft window | More frequent logins |
| 90 days | Least friction | Long window for a stolen token |
| Custom header and Origin check (chosen) / Origin only | Two independent checks on top of SameSite=Strict | One more header for the client to send |
| Generic error for unverified (chosen) / explicit "verify your email" | Does not reveal which emails exist (QuietLogin) | A real user who forgot to verify gets no hint on the login page |

## Consequences

- The active-devices screen (a later PR) is how a user ends a stolen but active session.
- A hard cap on session age can be added later without a schema change.
- A user who skipped verification must find the original email. A "resend verification" path is a separate, later decision.
- The OpenAPI contract documents the header and the 403 response.
