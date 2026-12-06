# Login and Sessions: Low-Level Design

- **Covers:** Slice 1 step 2a, as in PR #10 (`feat/be-login`, commit `18bf99b`). **Not on `main` yet**; re-check line numbers after the merge.
- **Read first:** [`login-and-sessions-hld.md`](login-and-sessions-hld.md) for the plain-language picture and glossary. Sign-up classes (`RegistrationService`, `PasswordHasher`, `AuthEvents`, `TokenCodec`, the outbox) are in [`foundations-and-signup-lld.md`](foundations-and-signup-lld.md).
- **Citations:** `path:line` refers to the commit above. `B/` means `backend/src/main/java/dev/devpath/`, `T/` means `backend/src/test/java/dev/devpath/`.
- **Rule:** every number below comes from the code or an ADR. Gaps are under [Open questions](#12-open-questions).

## 1. Package and class map

```mermaid
flowchart TB
    subgraph identity
        web["identity.web: AuthController, RefreshCookie"]
        session["identity.session: LoginService, SessionService, AccessTokens,<br/>TokenSigningConfiguration, DeviceLabel, AuthSession, RefreshToken"]
        account["identity.account: UserRepository, PasswordHasher, AuthEvents, EmailAddress"]
        token["identity.token: TokenCodec"]
    end
    subgraph platform
        sec["security: SecurityConfiguration, CookieEndpointGuard"]
        pweb["web: Problems, ApiExceptionHandler"]
        oapi["openapi: OpenApiConfiguration"]
    end
    web --> session
    web --> account
    session --> account
    session --> token
    web --> pweb
    sec --> pweb
```

`platform` does not depend on `identity`: the security layer finds the JWT decoder as a Spring bean, not by class (`T/ModularityTest.java` verifies the boundaries and passes).

### `identity.session` (new)

| Class | Responsibility | File |
| --- | --- | --- |
| `LoginService` | Normalise email, check password (or decoy), decide, record events, start a session. | `B/identity/session/LoginService.java:22`, `login` at `:54` |
| `SessionService` | `start`: save session and first refresh token, issue the access token. Needs an open transaction. | `.../SessionService.java:12`, `start` at `:32` |
| `AccessTokens` | Builds and signs the JWT. | `.../AccessTokens.java:16`, `issue` at `:31` |
| `TokenSigningConfiguration` | Beans for the HMAC key, `JwtEncoder`, `JwtDecoder`. | `.../TokenSigningConfiguration.java:29` |
| `DeviceLabel` | `from(userAgent)` gives "Browser on OS"; `truncate` caps the stored copy. | `.../DeviceLabel.java:4`, `:11`, `:24` |
| `AuthSession` | JPA entity for `auth_sessions`. | `.../AuthSession.java:17` |
| `RefreshToken` | JPA entity for `refresh_tokens`; `first(...)` starts a new family. | `.../RefreshToken.java:17`, `:55` |
| `AuthSessionRepository`, `RefreshTokenRepository` | Spring Data repositories, package-private. | same package |

### `identity.web`

| Class | Responsibility | File |
| --- | --- | --- |
| `AuthController` | Adds `POST /login` (`:98`) and `GET /me` (`:127`). Maps `InvalidCredentialsException` to a 401 problem with code `INVALID_CREDENTIALS`. | `B/identity/web/AuthController.java:34` |
| `RefreshCookie` | Builds the `__Secure-refresh` cookie. | `B/identity/web/RefreshCookie.java:7`, `issue` at `:14` |

### `platform`

| Class | Responsibility | File |
| --- | --- | --- |
| `SecurityConfiguration` | Public and protected routes, the guard, bearer-token handling, 401 and 403 bodies. | `B/platform/security/SecurityConfiguration.java:30` |
| `CookieEndpointGuard` | Servlet filter for POSTs to login, refresh and logout. | `B/platform/security/CookieEndpointGuard.java:26` |
| `OpenApiConfiguration` | Adds the `bearer` security scheme. | `B/platform/openapi/OpenApiConfiguration.java:42` |

## 2. Data model

Migration: `backend/src/main/resources/db/migration/V3__identity_sessions.sql`. Conventions follow ADR-0006 (UUIDv7 keys, plural tables, `timestamptz`, `version`, `created_at`, `updated_at`).

```mermaid
erDiagram
    users ||--o{ auth_sessions : "has"
    auth_sessions ||--o{ refresh_tokens : "has"
    refresh_tokens ||--o{ refresh_tokens : "parent_id"
    users ||--o{ auth_events : "logged for"
    auth_sessions {
        uuid id PK
        uuid user_id FK
        text device_label
        text ip "unused"
        text user_agent
        timestamptz last_seen_at
        timestamptz revoked_at
    }
    refresh_tokens {
        uuid id PK
        uuid session_id FK
        uuid family_id
        uuid parent_id FK
        text token_hash UK
        timestamptz expires_at
        timestamptz used_at
        timestamptz revoked_at
    }
```

| Table | Notes |
| --- | --- |
| `auth_sessions` | `user_id` and `session_id` links cascade on delete. Partial index `auth_sessions_active_idx (user_id) where revoked_at is null` serves the future "my active devices" query. `ip` exists but nothing writes it (ADR-0016). `last_seen_at` is set only at creation for now. |
| `refresh_tokens` | `token_hash` has a unique index, so a hash can exist only once. Indexes on `session_id` and `family_id`. `parent_id` is `on delete set null`. `family_id` is a fresh UUIDv7 for the first token of a session. `parent_id`, `used_at` and `revoked_at` are not written yet; rotation will use them. `expires_at` is not in the spec's field list and was added for the 30-day lifetime. |
| `auth_events` | Existing table. This step records `LOGIN` and `LOGIN_FAILED`. No email, password or IP. |

## 3. API contract

The source of truth is `docs/api/openapi.json` (`/api/auth/login` at `:11`, `/api/auth/me` at `:48` on the branch). Errors use RFC 9457 problem details with extra fields `code` and `requestId` (ADR-0005).

### `POST /api/auth/login`

| Item | Value |
| --- | --- |
| Public | Yes (`permitAll`, `B/platform/security/SecurityConfiguration.java:60`) |
| Required headers | `Content-Type: application/json`, `Origin` (an allowed origin), `X-DevPath-CSRF: 1` |
| Body | `{"email": string, "password": string}`. Both required, at most 1000 characters each (`B/identity/web/AuthController.java`, `LoginRequest`). |
| 200 | `{"accessToken": "<jwt>", "tokenType": "Bearer", "expiresIn": 600, "user": {"id": uuid, "email": string}}` plus `Set-Cookie`. |
| Cookie | `__Secure-refresh=<43 characters>; Path=/api/auth; Max-Age=2592000; HttpOnly; Secure; SameSite=Strict` |
| 400 | Missing field, field over 1000 characters, or malformed JSON. Problem with `errors` list. |
| 401 | `code: INVALID_CREDENTIALS`, `detail: "Invalid email or password."`. Same for every failure. No `Set-Cookie`. |
| 403 | The guard refused the request. `code: FORBIDDEN`. |
| 503 | Hashing capacity exhausted. `code: SERVICE_BUSY`, `Retry-After: 2` (ADR-0013). |

The 200 response carries `Cache-Control` containing `no-store` (Spring Security's default headers; asserted at `T/identity/LoginIT.java:76`).

### `GET /api/auth/me`

| Item | Value |
| --- | --- |
| Auth | `Authorization: Bearer <access token>` (`authenticated()`, `SecurityConfiguration.java:63`) |
| 200 | `{"id": uuid, "email": string, "emailVerified": boolean}` |
| 401 | No token, invalid, expired or altered token, or the user no longer exists. `code: UNAUTHORIZED`. |

## 4. Access token

Built in `B/identity/session/AccessTokens.java:31`, configured in `TokenSigningConfiguration.java`.

| Part | Value |
| --- | --- |
| Algorithm | HS256 |
| Header | `alg`, `kid` (from `devpath.tokens.key-id`, default `k1`) |
| `iss` | `devpath` (`TokenSigningConfiguration.java:31`) |
| `sub` | user id |
| `iat`, `exp` | now, now + 10 minutes (`AccessTokens.java:18`) |
| `sid` | session id |
| `membership_version` | always `0` until memberships exist (Slice 2) |

**Key handling** (`TokenSigningConfiguration.java:36`):

1. If `devpath.tokens.signing-key` is set, it must be at least 32 bytes (UTF-8), else startup fails.
2. If it is blank and `devpath.tokens.allow-ephemeral-key` is not true, startup fails with a message naming `DEVPATH_TOKENS_SIGNING_KEY`.
3. If it is blank and the ephemeral flag is true (dev profile and the test setup), a random 32-byte key is made and a warning is logged. Tokens stop working on restart.

The encoder registers the key as a JWK that carries the `kid` (`:58`). Without that, the encoder could not match the key to the header and every login returned 500 (found during testing).

**Verification** (`:68`): `NimbusJwtDecoder` with HS256, validators for expiry and `iss == devpath`. Spring Security's resource-server support calls it for every request that carries a bearer token. It does not touch the database.

## 5. Flows at class level

### 5.1 Login

```mermaid
sequenceDiagram
    participant F as CookieEndpointGuard
    participant C as AuthController
    participant L as LoginService
    participant U as UserRepository
    participant P as PasswordHasher
    participant S as SessionService
    participant E as AuthEvents
    F->>C: login(LoginRequest, User-Agent)
    C->>L: login(email, password, userAgent)
    L->>L: EmailAddress.normalize
    L->>U: findByEmail
    L->>P: matches(password, userHash or decoyHash)
    alt not found, wrong password, unverified or locked
        L->>E: record LOGIN_FAILED (own transaction, only if user exists)
        L-->>C: throw InvalidCredentialsException
        C-->>C: 401 INVALID_CREDENTIALS
    else ok
        Note over L,S: one transaction
        L->>S: start(userId, userAgent)
        S->>S: save AuthSession, save RefreshToken (hash only), AccessTokens.issue
        L->>E: record LOGIN
        L-->>C: LoggedIn(userId, email, StartedSession)
        C-->>C: 200 + Set-Cookie (RefreshCookie.issue)
    end
```

Decisions inside `LoginService.login` (`:54-70`):

- `passwordOk` is true only if the password is at most 128 characters (`RegistrationService.MAX_PASSWORD_LENGTH`) **and** it matches. The hash compared against is the user's, or `decoyHash` if no user was found. `decoyHash` is created once in the constructor (`:51`) from a random string.
- The password check runs **before** any transaction opens, as in sign-up, so a slow hash never holds a database connection.
- Failure condition: `found.isEmpty() || !passwordOk || !canSignIn(user)`. `canSignIn` is "email verified and not locked" (`:72`). A user is locked while `locked_until` is in the future.
- `LOGIN_FAILED` is recorded in its own transaction and only when the user exists. Unknown addresses leave no event (there is no user id to store, and the event log never stores emails).
- Success runs `sessions.start` and `events.record("LOGIN")` in **one** transaction through `TransactionTemplate`. `SessionService.start` is `@Transactional(propagation = MANDATORY)`, so calling it without a transaction fails loudly.

### 5.2 Session creation (`SessionService.start`, `:32`)

1. `now = Instant.now()`.
2. Save `AuthSession(userId, DeviceLabel.from(ua), DeviceLabel.truncate(ua), now)`.
3. `refresh = TokenCodec.newToken()` (32 random bytes, URL-safe, 43 characters).
4. Save `RefreshToken.first(sessionId, TokenCodec.hash(refresh), now + 30 days)`. Only the SHA-256 hex is stored.
5. Return `StartedSession(sessionId, accessToken, refresh)`. The raw refresh value exists only in memory and in the cookie.

### 5.3 Request with a bearer token

```mermaid
sequenceDiagram
    participant B as Browser
    participant R as Bearer resolver
    participant D as JwtDecoder
    participant C as AuthController
    B->>R: GET /api/auth/me + Authorization
    R->>D: token string
    alt bad signature, expired, wrong issuer
        D-->>B: 401 problem (entry point)
    else valid
        D->>C: Jwt principal
        C->>C: UserRepository.findById(sub)
        C-->>B: 200, or 401 if the user is gone
    end
```

`SecurityConfiguration.bearerToken` (`:41`) returns no token for any POST whose path starts with `/api/auth/`. Reason: Spring's bearer filter rejects an invalid token even on a public endpoint. Without this rule, a tab holding an expired pass could not sign in or refresh.

### 5.4 Cookie guard (`CookieEndpointGuard`)

- Applies only to `POST` and only to the exact paths in `COOKIE_PATHS` (`SecurityConfiguration.java:33`): `/api/auth/login`, `/api/auth/refresh`, `/api/auth/logout`. Sign-up and verify-email are not guarded (tested).
- Passes if `X-DevPath-CSRF` equals exactly `1` **and** `Origin`, trimmed and lower-cased, is in the allowed set (`:51-58`).
- Otherwise writes a 403 problem directly (`:59-62`).
- Allowed set: each configured URL reduced to `scheme://host[:port]`, lower-cased (`:67`). Entries that are blank or not URLs are dropped. An empty set refuses everything.
- The filter is created with `new` inside the filter-chain method, not as a bean, so Spring Boot does not also register it as a plain servlet filter (`SecurityConfiguration.java:75`).
- It runs before `AuthorizationFilter` (`:76`).

## 6. Configuration

| Property | Environment variable | Default | Purpose |
| --- | --- | --- | --- |
| `devpath.tokens.signing-key` | `DEVPATH_TOKENS_SIGNING_KEY` | none | HMAC key, at least 32 bytes. Required outside dev. |
| `devpath.tokens.allow-ephemeral-key` | none | `false` (`true` in `application-dev.yml` and `IntegrationTest`) | Permit a random key. |
| `devpath.tokens.key-id` | none | `k1` | The `kid` header value. |
| `devpath.security.allowed-origins` | `DEVPATH_SECURITY_ALLOWED_ORIGINS` | falls back to `devpath.public-base-url` | Comma-separated allowed origins for the guard. |
| `devpath.public-base-url` | `DEVPATH_PUBLIC_BASE_URL` | `http://localhost:5173` in dev only | Also used for email links. |
| `devpath.hashing.max-concurrent`, `devpath.hashing.wait` | none | `2`, `PT2S` | From sign-up (ADR-0013). |

Fixed in code: access-token lifetime 10 minutes, refresh lifetime 30 days (`SessionService.REFRESH_LIFETIME`), minimum key length 32 bytes, User-Agent stored up to 512 characters (`DeviceLabel.java:7`), body fields up to 1000 characters.

## 7. Device labels

`DeviceLabel.from` (`:11`) checks the User-Agent text in a fixed order, because browsers imitate each other:

- **Browser:** Edge (`Edg/`, `EdgA/`, `EdgiOS/`), Opera (`OPR/`), Firefox (`Firefox/`, `FxiOS/`), Chrome (`Chrome/`, `CriOS/`), Safari (`Safari/`). Edge and Opera also say "Chrome", and Chrome also says "Safari", so the order matters.
- **System:** iOS (`iPhone`, `iPad`), Android, Windows, macOS (`Macintosh`, `Mac OS X`), ChromeOS (`CrOS`), Linux. iOS says "like Mac OS X" and Android says "Linux", so those are checked first.
- Result is `"<Browser> on <System>"`. If one half is unknown it becomes "Browser" or "unknown system". If both are unknown, or the header is missing or blank, the label is `Unknown device`.

The label is cosmetic. It is client-supplied and must never drive a security decision (ADR-0016).

## 8. Concurrency and edge cases

| Case | Behaviour | Evidence |
| --- | --- | --- |
| Four logins at once for one account | Four sessions and four distinct refresh-token hashes. No shared state is written. The hasher serialises beyond 2 at once. | `T/identity/LoginIT.java:201` |
| Unknown email, wrong password, unverified, malformed email, 500-character password | All give the same status, code and detail; no cookie; no session row | `:152` |
| Locked account | Same 401 | `:175` |
| Wrong password for a real account | One `LOGIN_FAILED` event. For an unknown address, none. | `:181` |
| Empty object or non-JSON body | 400 | `:189` |
| Email with capitals | Matches (`Ada@Example.com` finds `ada@example.com`) | `:70` |
| Forged payload with the original header and signature | 401 | `:133` |
| No token, or garbage token, on `/me` | 401 with code `UNAUTHORIZED` | `:125` |
| Expired or garbage bearer token on a login POST | Ignored; login proceeds | `:256` |
| Missing stamp, wrong stamp value, no Origin, other Origin, `null`, wrong port, look-alike host | 403, no session created | `:221`, `:236`, `:246` |
| Sign-up without the stamp | Still 202 | `:265` |
| Hash capacity exhausted | 503 with `Retry-After` | ADR-0013; `PasswordHasherTest` |
| Database unavailable | Unhandled exception becomes a 500 problem with a generic message (`ApiExceptionHandler`). Not specially tested for login. | `B/platform/web/ApiExceptionHandler.java` |
| Password over 128 characters | Not hashed, 401 | `LoginService.java:57` |

## 9. Error handling

| Source | Becomes |
| --- | --- |
| `InvalidCredentialsException` | Caught in `AuthController.login` and turned into 401 `INVALID_CREDENTIALS`. It lives in `identity` so `platform` need not depend on it. |
| Bean validation failure, malformed JSON | 400 through `ApiExceptionHandler` |
| `ServiceBusyException` | 503 with `Retry-After: 2` |
| Guard refusal | 403, written by the filter |
| Missing or invalid bearer token | 401 from the resource-server entry point (`SecurityConfiguration.java:79`) |
| Anything else | 500 with a generic message; the detail is logged, not returned |

## 10. Tests

| Test | Covers |
| --- | --- |
| `T/identity/LoginIT.java` (18 tests) | Everything in section 8, plus the cookie flags (`:70`), that the body never holds the refresh token, that only a hash is stored, the device label, the `sid` claim and `kid` header (`:100`), and `membership_version` = 0 |
| `T/identity/DeviceLabelTest.java` | Seven common User-Agents, missing or unknown headers, truncation |
| `T/ApplicationIT.java` | Flyway applied three migrations and created exactly the seven expected tables |
| `T/OpenApiContractIT.java` | The committed `docs/api/openapi.json` matches the running app |
| `T/ModularityTest.java` | Module boundaries still hold |

Gaps: no test for key rotation (not implemented), a missing signing key at startup, a short key, or timing equality between failure paths.

## 11. Run and verify locally (Git Bash)

These steps mirror what `LoginIT` does. I did not run them by hand; the automated tests are what I ran.

```bash
docker compose up -d                        # Postgres, Redis, Mailpit
cd backend && ./gradlew bootRun             # dev profile: random signing key, allowed origin http://localhost:5173

# 1. sign up, then open http://localhost:8025 (Mailpit) and copy the token from the email link
curl -s -X POST localhost:8080/api/auth/register -H 'Content-Type: application/json' \
  -d '{"email":"ada@example.com","password":"a-long-enough-passphrase"}'
curl -s -X POST localhost:8080/api/auth/verify-email -H 'Content-Type: application/json' \
  -d '{"token":"PASTE_TOKEN"}'

# 2. log in (-i shows the Set-Cookie header)
curl -i -X POST localhost:8080/api/auth/login \
  -H 'Content-Type: application/json' -H 'Origin: http://localhost:5173' -H 'X-DevPath-CSRF: 1' \
  -d '{"email":"ada@example.com","password":"a-long-enough-passphrase"}'

# 3. call a protected endpoint with the accessToken from step 2
curl -i localhost:8080/api/auth/me -H "Authorization: Bearer PASTE_ACCESS_TOKEN"

# 4. see the guard refuse a request without the stamp (expect 403)
curl -i -X POST localhost:8080/api/auth/login -H 'Content-Type: application/json' \
  -H 'Origin: http://localhost:5173' -d '{"email":"a@b.co","password":"x"}'
```

Run the automated checks with `./gradlew test --tests dev.devpath.identity.LoginIT` while iterating, and `./gradlew build` once before pushing.

**Outside dev:** set `DEVPATH_TOKENS_SIGNING_KEY` (32 or more characters) and `DEVPATH_PUBLIC_BASE_URL` (or `DEVPATH_SECURITY_ALLOWED_ORIGINS`), or the app will not start or will refuse every cookie request.

## 12. Open questions

1. **Session `last_seen_at`** is set only when the session is created. Whether and when to update it is undecided (it will matter for the devices screen).
2. **`refresh_tokens.parent_id`, `used_at`, `revoked_at`** are unused until rotation lands in the next backend PR.
3. **`/me` does not check that the session is still active**, by design (ADR-0012: no denylist, up to 10 minutes of lag).
4. **`Secure` cookie on plain `http://localhost`** in Safari is unverified (see the HLD).
5. **Timing equality** between failure paths is by design but unmeasured. The extra `LOGIN_FAILED` insert for existing accounts is the known difference.
6. **A missing allowed origin in production** makes every cookie request return 403 rather than failing startup. Whether to fail startup instead is not decided.
7. **Key rotation procedure** is not decided (ADR-0012).
8. **Per-class line numbers** will shift when #10 changes or merges; regenerate the citations then.
