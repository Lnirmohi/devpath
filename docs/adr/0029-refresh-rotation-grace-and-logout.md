# ADR-0029: Refresh rotation, grace window and logout

- **Status:** Proposed
- **Date:** 2026-12-19

## Context

ADR-0012 and ADR-0018 fix the token shapes, the 30-day renewing lifetime, the cookie, and the CSRF header. They say a replay "outside the 10-second grace window" revokes the family and session, but not what the server answers inside the window, what `refresh` and `logout` return, or what each failure looks like. This ADR fills those gaps for Slice 1 step 2b. It touches authentication, so it waits for the architect.

The architect chose the grace behaviour on 2026-12-19 (option 1 below). The rest are proposals for approval.

## Decision

**Refresh** (`POST /api/auth/refresh`, cookie only, needs the CSRF header and an allowed Origin):

- The server finds the refresh token by its hash and claims it with one conditional update (`used_at` set only if it is still null). Exactly one of several concurrent requests wins the claim.
- The winner creates a child token in the same family (`parent_id` set, 30 days from now), sets it as the cookie, updates the session's `last_seen_at`, and returns `200` with `{ accessToken, tokenType, expiresIn }`. The body has no user object; `GET /api/auth/me` already gives that.
- **Grace (chosen):** a token whose `used_at` is within the last 10 seconds, on a session that is still active, gets a fresh access token and no `Set-Cookie`. No second refresh token is created. This is the TabSafe case: two tabs send the same old cookie at once, the first rotates, the second only gets an access token, and the cookie the browser holds is the first tab's new one.
- **Reuse:** a token used more than 10 seconds ago and presented again revokes the whole session and every token in its family, records the event `REFRESH_REUSE`, clears the cookie and answers `401`.
- **Failures** (unknown, expired or revoked token, revoked session) all answer the same `401` with `code: INVALID_REFRESH` and clear the cookie. They do not say which case it was.
- The grace length is configuration (`devpath.auth.refresh-grace`, default 10 seconds).

**Logout** (`POST /api/auth/logout`, cookie only, same CSRF rules):

- Revokes the session and all its refresh tokens, clears the cookie, answers `204`.
- It answers `204` and clears the cookie even when the cookie is missing, unknown or already revoked, so a second tab's logout is not an error. It records `LOGOUT` only when it actually revoked a session.
- The access token keeps working for up to 10 minutes (ADR-0012).

**`last_seen_at`** is updated on each successful refresh (this answers open question 1 of the login LLD). It is not updated on grace answers.

No schema change is needed; V3 already has the columns.

## Options considered

Grace behaviour, when a just-rotated token is presented again within 10 seconds:

| Option | For | Against |
| --- | --- | --- |
| Access token only, no new refresh token (chosen) | No second refresh token is minted; a replayed old token in the window yields only a 10-minute access token | The second caller cannot learn the new cookie, which is fine because the browser already holds it |
| Issue a second child token | Both callers get a token | The chain forks into two valid children, the last cookie written may be the wrong one, reuse detection gets harder |
| Return the same new token again | Both callers are identical | Needs the new token kept retrievable, which breaks "stored hashed" |

## Consequences

- A refresh token stolen and replayed inside the 10-second window gets a 10-minute access token. That is the accepted cost of TabSafe on the server; outside the window the family dies.
- Reuse detection logs out the real user too. That is intended: it is the signal that a token leaked.
- The TabSafe server half gets a failure-mode test (two parallel refreshes) and a write-up in `docs/bugs/`. The browser half (Web Locks, BroadcastChannel) comes with the frontend PR.
- The API contract gains two endpoints and `INVALID_REFRESH`. The OpenAPI file and generated types change with the backend PR.
- Not decided here: the sessions list and revoke endpoints, password reset, throttling, and the secret rotation procedure.
