# ADR-0012: Access tokens, refresh tokens and CSRF

- **Status:** Accepted
- **Date:** 2026-12-06

## Context

The spec fixes the token shape. This ADR records the details needed to build it, and how cookie requests are protected.

## Decision

**Access token**

- JWT signed with HS256, 10-minute lifetime, built with Spring Security's oauth2-resource-server support.
- The secret comes from an environment variable. A `kid` header lets the secret rotate or move to an asymmetric key later.
- Claims: user id, `sid` (session id) and `membership_version` (spec).
- Kept in memory only.
- No denylist now. After a device is killed or a logout, the access token works for up to 10 minutes, but the refresh token dies immediately. Slice 2 LiveRoles adds a push channel that can end access instantly. A per-request Redis denylist check would spend Upstash commands.

**Refresh token**

- Opaque, stored hashed, rotated on every use. Lifetime: 30 days, renewed on use ([ADR-0018](0018-session-lifetime-csrf-and-login-rules.md); this was 14 days absolute).
- Cookie `__Secure-refresh`, `Path=/api/auth`, `HttpOnly; Secure; SameSite=Strict`. The path is widened from the spec's `/api/auth/refresh` so logout also receives it. This rules out the `__Host-` prefix, which requires `Path=/`.
- Replaying a used token outside the 10-second grace window revokes the whole family and session (already in the spec).

**CSRF**

- Spring's CSRF tokens are turned off.
- Cookie-using endpoints (login, refresh, logout) require a custom header and a matching `Origin`, on top of `SameSite=Strict`.
- Frontend and API share one origin (ADR-0009), and `onrender.com` is on the Public Suffix List, so other Render sites are not same-site.

## Options considered

| Option | For | Against |
| --- | --- | --- |
| JWT access + opaque refresh (chosen) | Matches the spec; no store lookup per request | Revocation delayed up to 10 minutes |
| Server-side sessions | Instant revocation | Lookup on every request; departs from the spec |
| Asymmetric keys | Verifiers need no shared secret | More key handling; not needed with one service. `kid` keeps the door open |
| Double-submit CSRF cookie | Standard pattern | Extra cookie; custom header plus Origin is enough with SameSite=Strict |

## Consequences

- The header name and Origin rules are in [ADR-0018](0018-session-lifetime-csrf-and-login-rules.md).
- The 10-minute window after revocation is accepted until Slice 2.
- The secret rotation procedure is not yet decided.
- The spec is updated for the cookie name and path.
