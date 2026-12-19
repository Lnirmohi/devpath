# Refresh and Logout: Low-Level Design

- **Covers:** Slice 1 step 2b, as built in the PR that merged it. Citations (`B/` is `backend/src/main/java/dev/devpath/identity/`) are in "As built" below. Decisions: [ADR-0029](../adr/0029-refresh-rotation-grace-and-logout.md) (**Proposed**). Plain-language picture: [refresh-and-logout-hld.md](refresh-and-logout-hld.md).
- **Status:** everything below is **proposed** except the grace behaviour, which the architect chose. The endpoint shapes, the `INVALID_REFRESH` code, the always-204 logout, the `last_seen_at` rule and the config key become settled when ADR-0029 is accepted.
- **Existing code this builds on:** `identity.session.SessionService`, `RefreshToken`, `RefreshTokenRepository`, `AuthSession`, `identity.web.AuthController` and `RefreshCookie`, `identity.account.AuthEvents` (`record(userId, type)`), `platform.security.SecurityConfiguration` (the cookie paths and the guard already list `/api/auth/refresh` and `/api/auth/logout`).
- **Rule:** line numbers shift when these files change; regenerate the citations then.

## 1. Changes by package

| Package | Change |
| --- | --- |
| `identity.session` | `SessionService` gains `refresh(rawToken)` and `logout(rawToken)`. New `RefreshStore` (JDBC) holds the SQL: token lookup and re-read, session lock, claim, child insert, touch, revoke session and family. New sealed `RefreshOutcome`. The JPA repositories and `RefreshToken` are unchanged. |
| `identity.web` | `AuthController` gains `POST /refresh` and `POST /logout`. `RefreshCookie` gains `clear()`. New record `RefreshResponse`. |
| `identity.account` | `AuthEvents` records `REFRESH_REUSE` and `LOGOUT` (no IP, ADR-0016). |
| `platform.security` | None. Both paths are already cookie paths guarded by the CSRF header and Origin check. |
| config | `devpath.auth.refresh-grace` (default `PT10S`). |
| database | None. V3 has `used_at`, `revoked_at`, `parent_id`, `family_id`. |

## 2. API contract (proposed)

### `POST /api/auth/refresh`

- Needs: cookie `__Secure-refresh`, header `X-DevPath-CSRF: 1`, allowed `Origin`. No body, no bearer token.
- `200`: `{ "accessToken": "...", "tokenType": "Bearer", "expiresIn": 600 }`. Sets a new cookie, except inside the grace window, where there is no `Set-Cookie`.
- `401`: problem+json, `code: INVALID_REFRESH`, message "Sign in to continue.". Sets an expired cookie.
- `403`: from the guard when the header or Origin is wrong.

### `POST /api/auth/logout`

- Same requirements.
- `204` always (after the guard). Sets an expired cookie.

### Clearing the cookie

`RefreshCookie.clear()` uses the same name, `Path=/api/auth`, `Secure`, `HttpOnly` and `SameSite=Strict` as `issue()`, with `Max-Age=0`. A different path or attribute set would leave the browser's cookie in place.

## 3. Refresh at class level

The service never throws for the four outcomes below, so a revoke cannot be rolled back by a failing request. It returns a sealed `RefreshOutcome`:

- `Rotated(accessToken, newRefreshToken)`
- `GraceOnly(accessToken)`
- `Reused` (the session and family were revoked and committed)
- `Invalid`

The controller maps `Rotated` to `200` plus `Set-Cookie`, `GraceOnly` to `200` without `Set-Cookie`, and `Reused` and `Invalid` to the same `401` with the cleared cookie. Unexpected exceptions still roll back and become `500`.

`SessionService.refresh(rawToken)` runs in one transaction. `now` is read once from the application clock and used for every write and comparison in the call:

1. `hash = TokenCodec.hash(rawToken)`; look up the token's id and session id by `token_hash` (a projection, not an entity). Not found: `Invalid`.
2. **Lock the session row** (`select revoked_at ... for update` on `auth_sessions`, returning `revoked_at` as a projection). Session `revoked_at` set: `Invalid`. Logout takes the same lock, so a logout and a refresh of one session run one after the other, never interleaved.
3. **Read the token again after the lock** (projection: `revoked_at`, `expires_at`, `used_at`, `family_id`). Token `revoked_at` set, or `expires_at <= now`: `Invalid`. This check comes before any grace check, so a revoked or expired token never gets a grace answer.
4. Claim: `update refresh_tokens set used_at = :now, version = version + 1, updated_at = :now where id = :id and used_at is null`.
   - One row updated (**won**): insert the child (`family_id` and `session_id` copied, `parent_id` = this token, new hash, expiry `now + 30 days`); `touch` the session (`last_seen_at = now`); issue the access token; return `Rotated`.
   - Zero rows (**lost**): read `used_at` again with a projection query (see 5). If `now - used_at < grace` (strictly less): return `GraceOnly`. Otherwise this is reuse (next step).
5. **Reuse:** bulk-revoke the session and every token of the family, record `REFRESH_REUSE`, and return `Reused`. The transaction commits normally, so the revoke persists.

Because the session row is locked from step 2, a concurrent logout cannot commit between a claim and the child insert, and concurrent refreshes of one session are serialised. The conditional update in step 4 still decides the winner if a lock is ever dropped.

## 4. Logout at class level

`SessionService.logout(rawToken)`: look up by hash; if found, lock the session row, then if it is not yet revoked set `revoked_at` on the session and on all tokens of its family and record `LOGOUT`. The controller always answers `204` and clears the cookie.

## 5. Bulk updates

`revokeFamily`, `revoke`, `touch` and `claim` are single `update ... where` statements (JPQL or SQL), not entity loads, so they cannot raise an optimistic-lock error that would surface as a `500`. Each bumps `version = version + 1` and sets `updated_at`, to keep the entities' `@Version` and audit column honest. The statements are idempotent: they filter on `revoked_at is null` or `used_at is null`.

**Reads must reach the database.** A bulk update bypasses Hibernate's persistence context, and a plain entity read after one can return the cached, stale row. The build avoids the problem by construction: `RefreshStore` uses `JdbcTemplate` for every statement in refresh and logout (lookup, session lock, re-reads, claim, child insert, touch, revokes), inside the caller's JPA transaction and on its connection. No entity is loaded in these paths, so there is no persistence context to go stale, and the child token is inserted with ids only. This replaces the earlier plan of projection queries plus `clearAutomatically`. Invariant relied on: every token revocation also revokes its session, so the session check in step 2 covers a token revoked before the lock.

## 6. Concurrency and edge cases

- **Two requests, one token:** serialised by the session lock; the first claims; the second loses the claim and takes the grace path.
- **Many requests, one token:** same; at most one child exists per parent.
- **Logout during a refresh:** one runs entirely before the other. If logout goes first, refresh fails at step 2. If refresh goes first, its child is in the family when logout revokes it.
- **Clock:** the application clock is used for `used_at` and for the grace comparison, in the same call. With several instances, clock skew between them shifts the window by the skew; it is not corrected.
- **Expired token that was never used:** fails at step 3; nothing is revoked.
- **Malformed cookie value:** hashed like any other; not found; `Invalid`.
- **Grace is a window, not a counter:** inside it, every replay of the used token gets a fresh 10-minute access token and `used_at` is not extended. Count and rate are bounded only by the throttling that comes later.
- **Lost response:** see ADR-0029, "Needs the architect".

## 7. Error handling

All failures of refresh are the same `401`. Timing is the only difference an observer can measure: `Reused` writes rows and `Invalid` does not. The bodies and headers are identical. Unexpected exceptions follow the global handler (500, no detail). Logout never fails visibly after the guard.

## 8. Tests (Testcontainers, `RefreshIT`)

- Normal refresh rotates: the old token has `used_at`, a child exists, the cookie changes, the access token verifies.
- Two parallel refreshes with one token: exactly one `Set-Cookie`, both `200`, one child. This is the TabSafe server failure-mode test; its write-up goes in `docs/bugs/tabsafe.md` **in the backend PR**.
- Replay after the grace window: `401`, cookie cleared, `REFRESH_REUSE` recorded, and **the database rows are revoked after the 401** (session and every token in the family), proving the revoke was committed; the child no longer refreshes.
- Unknown, expired, revoked token and revoked session: identical `401` bodies and identical `Set-Cookie` headers.
- Missing cookie: `401`; missing CSRF header or foreign Origin: `403`.
- Logout: revokes, `204`, cookie cleared; a second logout and a logout with no cookie also `204`; refresh after logout fails.
- A logout racing a refresh: after both finish, no unrevoked token remains in the family.
- `last_seen_at` moves on rotation and not on a grace answer.
- Grace boundary: with `refresh-grace` set to zero, a second use is reuse (the comparison is strict).
- A revoked or expired token inside the grace window gets `401`, not a grace answer.
- Loser path: covered by the parallel-refresh test. With JDBC-only reads there is no persistence context to be warm, so the planned warm-context variant is not needed.
- A refresh that starts after a committed logout fails at the lock step (`everyKindOfFailureLooksTheSame`, `logoutEndsTheSessionAndIsHarmlessToRepeat`, and the logout race test).

## 9. Open questions

1. Expired-but-unused tokens are not purged; a cleanup job is not part of this step.
2. The sessions list and revoke endpoints stay for the next step (ADR-0014).
3. `REFRESH_REUSE` is recorded without IP (sessions store none, ADR-0016).

## 10. As built

| What | Where |
| --- | --- |
| Refresh flow | `B/session/SessionService.java:72` (lock `:82`, claim `:94`, reuse event `:110`) |
| Logout flow | `B/session/SessionService.java:119` (lock `:127`, event `:134`) |
| SQL | `B/session/RefreshStore.java` (`lockSession` `:61`, `claim` `:72`, `revokeFamily` `:115`) |
| Outcome type | `B/session/RefreshOutcome.java` |
| Endpoints | `B/web/AuthController.java:142` (`/refresh`), `:175` (`/logout`), `:161` (the shared 401) |
| Cookie clear | `B/web/RefreshCookie.java:25` |
| Public paths | `platform/security/SecurityConfiguration.java` (permit list) |
| Tests | `RefreshIT` (10), `RefreshGraceZeroIT` (1). The failure-looks-the-same test covers unknown, malformed, missing, expired, revoked-token, revoked-session and reused tokens, and compares whole response bodies. |

Deviations from the plan above: JDBC instead of repository methods and `RefreshToken.child` (see the reads note in section 5); the grace length defaults in code (`${devpath.auth.refresh-grace:PT10S}`), not in `application.yml`, to keep the gated config file unchanged.
