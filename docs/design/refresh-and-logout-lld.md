# Refresh and Logout: Low-Level Design

- **Covers:** Slice 1 step 2b, as planned. Nothing is built yet, so there are no code citations. Decisions: [ADR-0029](../adr/0029-refresh-rotation-grace-and-logout.md) (proposed). Plain-language picture: [refresh-and-logout-hld.md](refresh-and-logout-hld.md).
- **Existing code this builds on:** `identity.session.SessionService`, `RefreshToken`, `RefreshTokenRepository`, `AuthSession`, `identity.web.AuthController` and `RefreshCookie`, `platform.security.SecurityConfiguration` (the cookie paths and the guard already list `/api/auth/refresh` and `/api/auth/logout`).
- **Rule:** when the code lands, this document is updated with `path:line` citations in the same PR.

## 1. Changes by package

| Package | Change |
| --- | --- |
| `identity.session` | `SessionService` gains `refresh(rawToken)` and `logout(rawToken)`. `RefreshTokenRepository` gains `claim`, `findByTokenHash` and `revokeFamily`. `AuthSessionRepository` gains `revoke` and `touch`. `RefreshToken` gains `child(...)`. |
| `identity.web` | `AuthController` gains `POST /refresh` and `POST /logout`. `RefreshCookie` gains `clear()`. New records `RefreshResponse`. |
| `identity.account` | `AuthEvents` records `REFRESH_REUSE` and `LOGOUT`. |
| `platform.security` | None. Both paths are already cookie paths guarded by the CSRF header and Origin check. |
| config | `devpath.auth.refresh-grace` (default `PT10S`). |
| database | None. V3 has `used_at`, `revoked_at`, `parent_id`, `family_id`. |

## 2. API contract

### `POST /api/auth/refresh`

- Needs: cookie `__Secure-refresh`, header `X-DevPath-CSRF: 1`, allowed `Origin`. No body, no bearer token.
- `200`: `{ "accessToken": "...", "tokenType": "Bearer", "expiresIn": 600 }`. Sets a new cookie, except inside the grace window, where there is no `Set-Cookie`.
- `401`: problem+json, `code: INVALID_REFRESH`, message "Sign in to continue.". Sets an expired cookie.
- `403`: from the guard when the header or Origin is wrong.

### `POST /api/auth/logout`

- Same requirements.
- `204` always (after the guard). Sets an expired cookie.

## 3. Refresh at class level

`SessionService.refresh(rawToken, now)` runs in one transaction:

1. `hash = TokenCodec.hash(rawToken)`; load the row by `token_hash`. Not found: fail.
2. Load the session. `revoked_at` set: fail.
3. Token `revoked_at` set or `expires_at <= now`: fail.
4. Claim: `update refresh_tokens set used_at = :now where id = :id and used_at is null`. One row updated means this call won.
   - **Won:** insert the child (`family_id` and `session_id` copied, `parent_id` = this token, new hash, expiry `now + 30 days`); `auth_sessions.last_seen_at = now`; issue an access token; return the new raw token and the access token.
   - **Lost** (zero rows): reload `used_at`. If `now - used_at <= grace`: return an access token only. Otherwise reuse.
5. **Reuse:** `revoked_at = now` on the session and on every token with the same `family_id`; record `REFRESH_REUSE`; commit; fail. The revocation must commit even though the request fails, so it runs before the exception is thrown and the failure is mapped to `401` in the controller, not by rolling back.
6. Fail: the controller answers `401`, `INVALID_REFRESH`, and clears the cookie. The service never says which check failed.

## 4. Logout at class level

`SessionService.logout(rawToken)`: look up by hash; if found, set `revoked_at` on its session and on all tokens of its family (when not already revoked); record `LOGOUT` once if a session changed. The controller always answers `204` and clears the cookie.

## 5. Concurrency and edge cases

- **Two requests, one token:** the conditional update serialises them; exactly one wins; the other takes the grace path.
- **Many requests, one token:** same; at most one child exists per parent.
- **Grace arrives after the family was revoked:** the session check in step 2 fails it.
- **Clock:** `now` is read once per request; `used_at` and the grace comparison both use the database-written value.
- **Expired token that was never used:** fails at step 3; nothing is revoked.
- **Logout while a refresh is in flight:** the revoke sets `revoked_at`; the refresh either already claimed (and its child dies with the family) or fails at step 2.
- **Malformed cookie value:** hashed like any other; not found; fails the same way.

## 6. Error handling

All failures of refresh are the same `401`. Unexpected exceptions follow the global handler (500, no detail). Logout never fails visibly after the guard.

## 7. Tests (Testcontainers, `RefreshIT`)

- Normal refresh rotates: the old token is `used_at`, a child exists, the cookie changes, the access token verifies.
- Two parallel refreshes with one token: exactly one `Set-Cookie`, both `200`, one child.
- Replay after the grace window: session and whole family revoked, `REFRESH_REUSE` recorded, `401`, cookie cleared; the child no longer refreshes.
- Unknown, expired, revoked token and revoked session: identical `401` bodies.
- Missing cookie: `401`; missing CSRF header or foreign Origin: `403`.
- Logout: revokes, `204`, cookie cleared; a second logout and a logout with no cookie also `204`; refresh after logout fails.
- `last_seen_at` moves on rotation and not on grace.
- Grace length is read from configuration (a test sets it to zero to prove the boundary).
- The two-parallel-refresh test is the TabSafe server failure-mode test; its write-up goes in `docs/bugs/tabsafe.md`.

## 8. Open questions

1. Expired-but-unused tokens are not purged; a cleanup job is not part of this step.
2. The sessions list and revoke endpoints stay for the next step (ADR-0014).
3. `REFRESH_REUSE` is recorded without IP (sessions store none, ADR-0016).
