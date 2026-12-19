# ADR-0029: Refresh rotation, grace window and logout

- **Status:** Accepted (the lost-response handling below still awaits the architect; the design assumes the first option)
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
- **Failures** (unknown, expired or revoked token, revoked session) all answer the same `401` with `code: INVALID_REFRESH` and clear the cookie, with identical bodies and headers. They do not say which case it was. A revoked or expired token never gets a grace answer. Timing is the only difference an observer can measure (reuse writes rows).
- The grace test is strict: the second use is tolerated while `now - used_at` is less than the grace length, so a grace of zero disables it. The application clock is used for both sides.
- The service returns an outcome instead of throwing for reuse, so the revoke commits. The session row is locked for the duration of a refresh or logout, so the two cannot interleave.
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

- A refresh token stolen and replayed inside the 10-second window gets a 10-minute access token, and every further replay inside the window gets another. That is the accepted cost of TabSafe on the server; outside the window the family dies. Limiting the rate is part of the throttling PR.
- Reuse detection logs out the real user too. That is intended: it is the signal that a token leaked.
- The TabSafe server half gets a failure-mode test (two parallel refreshes) and a write-up in `docs/bugs/`. The browser half (Web Locks, BroadcastChannel) comes with the frontend PR.
- The API contract gains two endpoints and `INVALID_REFRESH`. The OpenAPI file and generated types change with the backend PR.

## Needs the architect

**Lost response.** If the response that carries the new cookie never reaches the browser (a dropped connection, or the tab closing right after the server rotated), the browser keeps the old, used token. The next refresh is more than 10 seconds later, so it counts as reuse and ends the session. The user must sign in again.

| Option | For | Against |
| --- | --- | --- |
| Accept it (recommended) | Simple; reuse detection stays strict; a flaky network costs one sign-in | Occasional unexpected sign-out on poor connections |
| Longer grace window | Fewer lost-response sign-outs | A copied token works as an access-token source for longer |
| Keep an unconfirmed child that the old token can still claim once | No sign-out | More state and a second valid token per rotation; reopens the "stored hashed" and fork questions |

Until the architect picks, the design assumes the first option.

## Not decided here

- Not decided here: the sessions list and revoke endpoints, password reset, throttling, and the secret rotation procedure.
