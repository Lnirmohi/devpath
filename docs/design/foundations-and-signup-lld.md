# Foundations and Sign-up: Low-Level Design

- **Covers:** Slice 0 and Slice 1 step 1, as on `main` at commit `1b50a0b`.
- **Read first:** [`foundations-and-signup-hld.md`](foundations-and-signup-hld.md) for the plain-language picture and glossary.
- **Citations:** `path:line` refers to that commit. Paths are relative to the repository root. `B/` means `backend/src/main/java/dev/devpath/`, `T/` means `backend/src/test/java/dev/devpath/`.
- **Rule:** every number below comes from the code or an ADR. Gaps are under [Open questions](#13-open-questions).

## 1. Package and class map

Spring Modulith splits the code into modules (`T/ModularityTest.java:9` verifies the boundaries). `platform` is an `OPEN` module (`B/platform/package-info.java:2`), so other modules may use its classes. `identity` has no `package-info.java`, so it is a default module.

```mermaid
flowchart TB
    subgraph identity
        web["identity.web: AuthController"]
        account["identity.account: services, handlers, User, repositories"]
        token["identity.token: AuthToken, TokenCodec"]
    end
    subgraph platform
        outbox["outbox"]
        mail["mail"]
        sec["security"]
        pweb["web: errors, request id, frontend"]
        ids["ids: Uuid7"]
        oapi["openapi"]
    end
    web --> account
    account --> token
    account --> outbox
    account --> mail
    account --> ids
    web --> pweb
```

### `identity.web`

| Class | Responsibility | File |
| --- | --- | --- |
| `AuthController` | `POST /api/auth/register` and `POST /api/auth/verify-email`. Package-private. Bean-validates bodies, delegates, maps the verify result to 204 or a 400 problem with code `INVALID_TOKEN`. | `B/identity/web/AuthController.java:21` |

### `identity.account`

| Class | Responsibility | File |
| --- | --- | --- |
| `RegistrationService` | Sign-up orchestration: normalise and validate, breach check, hash, then one transaction that inserts or detects the user, records an event and queues an email. | `.../RegistrationService.java:20` |
| `EmailVerificationService` | Consumes a verification token, marks the user verified, records an event. | `.../EmailVerificationService.java:10` |
| `PasswordHasher` | Argon2id with a fair semaphore that caps concurrent hashes. | `.../PasswordHasher.java:16` |
| `BreachedPasswords` (interface) | "Is this password known?" Must never throw. | `.../BreachedPasswords.java:4` |
| `HibpBreachedPasswords` | HIBP range API client (k-anonymity), fails open. | `.../HibpBreachedPasswords.java:25` |
| `EmailAddress` | Trim, lowercase, shape and length check. | `.../EmailAddress.java:8` |
| `User`, `UserRepository` | JPA entity and repository. Native `insertIfAbsent`, JPQL `markEmailVerified`. | `.../User.java:16`, `.../UserRepository.java:11` |
| `AuthEvents` | Append-only security log (`MANDATORY` transaction) and a `deleteOlderThanDays` method. | `.../AuthEvents.java:12` |
| `EmailTypes` | Outbox type names and the aggregate name `user`. | `.../EmailTypes.java:4` |
| `VerificationEmailHandler` | Outbox handler: retire old token, create new, send. | `.../VerificationEmailHandler.java:22` |
| `AlreadyRegisteredEmailHandler` | Outbox handler: send the "you already have an account" email. | `.../AlreadyRegisteredEmailHandler.java:12` |

### `identity.token`

| Class | Responsibility | File |
| --- | --- | --- |
| `TokenCodec` | Create 256-bit URL-safe tokens, validate their shape, SHA-256 hash them. | `B/identity/token/TokenCodec.java:12` |
| `AuthToken`, `AuthTokenPurpose` | Entity and enum (`EMAIL_VERIFICATION`, `PASSWORD_RESET`). | `.../AuthToken.java:18`, `.../AuthTokenPurpose.java:3` |
| `AuthTokenRepository` | `consume` (single use) and `invalidateOpen`, both single UPDATE statements. | `.../AuthTokenRepository.java:11` |

### `platform.outbox`

| Class | Responsibility | File |
| --- | --- | --- |
| `OutboxWriter` | Insert a row. `enqueueUnlessRecent` skips if the same type was queued for the aggregate within a window. Both require an existing transaction. | `B/platform/outbox/OutboxWriter.java:15` |
| `OutboxProcessor` | `drain(max)`: claim, run handler, mark done, or record failure. | `.../OutboxProcessor.java:21` |
| `OutboxPoller` | `@Scheduled` caller of `drain`. Only in the `worker` profile and when `devpath.outbox.poller-enabled` is not `false`. | `.../OutboxPoller.java:11-14` |
| `OutboxHandler`, `OutboxMessage` | Handler contract (`type()`, `handle()`) and the message record. | `.../OutboxHandler.java:8`, `.../OutboxMessage.java:7` |
| `OutboxProperties`, `OutboxConfiguration` | Settings record and `@EnableScheduling`. | `.../OutboxProperties.java:6`, `.../OutboxConfiguration.java:7` |

### `platform.mail`

| Class | Responsibility | File |
| --- | --- | --- |
| `EmailSender` | Send one message. No retries inside. | `B/platform/mail/EmailSender.java:4` |
| `SmtpEmailSender` | Spring `JavaMailSender` implementation. Exists only if `spring.mail.host` is set. Wraps failures in `EmailDeliveryException`. | `.../SmtpEmailSender.java:22-24` |
| `EmailMessage` | Validating record (no line breaks in `to` or `subject`, size limits). | `.../EmailMessage.java:6` |
| `EmailTemplates` | Builds the three emails. Exists only if `devpath.public-base-url` is set. HTML-escapes substituted values. | `.../EmailTemplates.java:11` |
| `DevPathMailProperties` | `devpath.mail.from`, `devpath.mail.from-name`. | `.../DevPathMailProperties.java:9` |

### `platform.security`, `platform.web`, other

| Class | Responsibility | File |
| --- | --- | --- |
| `SecurityConfiguration` | The filter chain: deny by default, public list, stateless, CSRF tokens off, JSON 401 and 403. | `B/platform/security/SecurityConfiguration.java:25` |
| `RequestIdFilter` | Highest-precedence filter. Sets `X-Request-Id`, request attribute and log MDC key `requestId`. | `B/platform/web/RequestIdFilter.java:19` |
| `ApiExceptionHandler` | Maps exceptions to problems (see section 8). | `B/platform/web/ApiExceptionHandler.java:22` |
| `Problems`, `FieldViolation` | Build problems with `code` and `requestId`. | `B/platform/web/Problems.java:9`, `.../FieldViolation.java:4` |
| `ProblemErrorController` | Problem body for errors raised outside MVC (such as filters). | `B/platform/web/ProblemErrorController.java:17` |
| `RequestValidationException`, `ServiceBusyException` | Domain exceptions that become 400 and 503. | `.../RequestValidationException.java:6`, `.../ServiceBusyException.java:4` |
| `FrontendPaths`, `FrontendResources` | Which GETs are the website, and how the built app is served with an `index.html` fallback. | `B/platform/web/FrontendPaths.java:10`, `.../FrontendResources.java:13` |
| `OpenApiConfiguration` | Declares the shared `Problem` and `FieldViolation` schemas. | `B/platform/openapi/OpenApiConfiguration.java:16` |
| `Uuid7` | UUIDv7 generator (`SecureRandom`, millisecond timestamp). | `B/platform/ids/Uuid7.java:8` |
| `DevpathApplication` | `@SpringBootApplication` entry point. | `B/DevpathApplication.java:6` |

### Build and runtime files

| File | Purpose |
| --- | --- |
| `backend/build.gradle.kts` | Gradle Kotlin DSL; Spring Boot 4.1.3, Java 25, Spotless, OWASP Dependency-Check, `-Werror`. |
| `backend/src/main/resources/application.yml` | Shared settings. |
| `backend/src/main/resources/application-dev.yml` | Local defaults matching `compose.yaml`. |
| `backend/src/main/resources/db/migration/V1__baseline.sql`, `V2__identity_signup.sql` | Flyway migrations. |
| `compose.yaml` | Postgres 16, Redis 7, Mailpit v1.34.1. Ports bound to `127.0.0.1`. |
| `Dockerfile` | Three stages: build frontend (Node 24), build backend (JDK 25), run on JRE 25 as user 1000. |
| `.github/workflows/ci.yml` | Backend build, frontend checks, dependency check. |
| `docs/api/openapi.json` | Committed, generated API contract. |

## 2. Data model

All tables come from `backend/src/main/resources/db/migration/V2__identity_signup.sql` ([ADR-0006](../adr/0006-database-conventions.md), [ADR-0011](../adr/0011-identity-data-model.md)). `V1__baseline.sql` creates nothing. IDs are application-generated UUIDv7. A test asserts the full table list (`T/ApplicationIT.java:46`).

```mermaid
erDiagram
    users ||--o{ auth_tokens : "has (cascade delete)"
    users |o--o{ auth_events : "about (set null on delete)"
    users {
        uuid id PK
        text email UK "lowercase, 3-254 chars"
        text password_hash
        timestamptz email_verified_at "null until verified"
        timestamptz locked_until "unused so far"
        bigint version
        timestamptz created_at
        timestamptz updated_at
    }
    auth_tokens {
        uuid id PK
        uuid user_id FK
        text purpose "EMAIL_VERIFICATION or PASSWORD_RESET"
        text token_hash UK "SHA-256 hex"
        timestamptz expires_at
        timestamptz used_at "null while open"
        bigint version
        timestamptz created_at
        timestamptz updated_at
    }
    auth_events {
        uuid id PK
        uuid user_id FK "nullable"
        text type
        text ip "never written yet"
        text user_agent "never written yet"
        timestamptz created_at
    }
    outbox_events {
        uuid id PK
        text aggregate "e.g. user"
        uuid aggregate_id "no foreign key"
        text type
        jsonb payload "default empty object"
        integer attempts
        timestamptz next_attempt_at
        timestamptz published_at "set when done"
        timestamptz dead_at "set when given up"
        text last_error
        timestamptz created_at
    }
```

### `users`

| Column | Type | Rules |
| --- | --- | --- |
| `id` | uuid | Primary key |
| `email` | text | Not null; check `email = lower(email)`; check length 3 to 254; unique index `users_email_key` |
| `password_hash` | text | Not null. Argon2id string with embedded parameters |
| `email_verified_at` | timestamptz | Nullable |
| `locked_until` | timestamptz | Nullable. Reserved for the hard lock in [ADR-0015](../adr/0015-login-throttling.md). No code reads or writes it yet (`User.java:30` maps it, getter only) |
| `version` | bigint | Not null, default 0. JPA `@Version` |
| `created_at`, `updated_at` | timestamptz | Not null, default `now()` |

### `auth_tokens`

| Column | Type | Rules |
| --- | --- | --- |
| `id` | uuid | Primary key |
| `user_id` | uuid | Not null, foreign key to `users`, `on delete cascade` |
| `purpose` | text | Not null; check in (`EMAIL_VERIFICATION`, `PASSWORD_RESET`) |
| `token_hash` | text | Not null; unique index `auth_tokens_token_hash_key` |
| `expires_at` | timestamptz | Not null |
| `used_at` | timestamptz | Nullable. Set when consumed or retired |
| `version`, `created_at`, `updated_at` | | As `users` |

Indexes: `auth_tokens_token_hash_key` (unique, lookup by hash) and partial `auth_tokens_open_idx (user_id, purpose) where used_at is null` (finds open tokens to retire).

### `auth_events`

| Column | Type | Rules |
| --- | --- | --- |
| `id` | uuid | Primary key |
| `user_id` | uuid | Nullable, foreign key to `users`, `on delete set null` |
| `type` | text | Not null. Values written today: `SIGN_UP`, `SIGN_UP_REPEAT_VERIFIED`, `SIGN_UP_REPEAT_UNVERIFIED`, `EMAIL_VERIFIED`, `EMAIL_VERIFICATION_REJECTED` |
| `ip`, `user_agent` | text | Nullable; the code does not fill them yet (`AuthEvents.java:10`) |
| `created_at` | timestamptz | Not null, default `now()` |

Index `auth_events_created_idx (created_at)` supports the 90-day cleanup. No `version` or `updated_at`: the table is append-only.

### `outbox_events`

| Column | Type | Rules |
| --- | --- | --- |
| `id` | uuid | Primary key |
| `aggregate`, `aggregate_id`, `type` | text, uuid, text | Not null. `aggregate_id` has no foreign key |
| `payload` | jsonb | Not null, default `{}`. Identity writes `{}` |
| `attempts` | integer | Not null, default 0 |
| `next_attempt_at` | timestamptz | Not null, default `now()` |
| `published_at` | timestamptz | Set when handled successfully |
| `dead_at` | timestamptz | Set when attempts reach the maximum |
| `last_error` | text | Class name and message, cut to 500 characters |
| `created_at` | timestamptz | Not null, default `now()` |

Indexes: partial `outbox_events_due_idx (next_attempt_at) where published_at is null and dead_at is null` (the claim query) and `outbox_events_aggregate_idx (aggregate_id, type, created_at)` (the flood check). Note: no `version` column, unlike the "every mutable row" rule in the spec; see Open questions.

## 3. API contract

The committed contract is `docs/api/openapi.json`; a test fails if it drifts (`T/OpenApiContractIT.java:30`). Paths have no version segment ([ADR-0005](../adr/0005-api-conventions.md)). Both endpoints accept and return JSON.

### `POST /api/auth/register`

Request (`AuthController.java:26`):

```json
{ "email": "string, required, max 1000", "password": "string, required, max 1000" }
```

| Status | When | Body |
| --- | --- | --- |
| 202 | Valid form. Same for a new, existing-verified and existing-unverified address. | `{ "message": "If this address can be registered, we have sent an email to it." }` |
| 400 | Missing or over-long field, bad email, password length outside 12 to 128, breached password, malformed JSON | Problem with `errors[]` for field problems |
| 415 | Content type is not JSON | Problem (`T/identity/RegistrationIT.java:177-190`) |
| 503 | More hashes waiting than the cap allows for 2 seconds | Problem, code `SERVICE_BUSY`, header `Retry-After: 2` |
| 500 | Unexpected error | Problem, generic message |

Field messages: email `Enter a valid email address.`; password `Use between 12 and 128 characters.` or `This password has appeared in a data breach. Choose a different one.` (`RegistrationService.java:61-68`). Email and password problems are returned together in one response.

### `POST /api/auth/verify-email`

Request: `{ "token": "string, required, max 1000" }` (`AuthController.java:30`).

| Status | When | Body |
| --- | --- | --- |
| 204 | Token matched an unused, unexpired `EMAIL_VERIFICATION` row | Empty |
| 400 | Malformed, unknown, expired, reused, or wrong-purpose token | Problem, code `INVALID_TOKEN`, detail `This link is invalid or has expired.` |
| 400 | Missing token or over 1000 characters | Problem with `errors[]` |
| 500 | Unexpected error | Problem, generic message |

### Error format ([ADR-0005](../adr/0005-api-conventions.md))

Content type `application/problem+json`. Fields: `type`, `title`, `status`, `detail`, `instance`, plus the extensions `code` (the HTTP status name such as `BAD_REQUEST`, or a specific code such as `INVALID_TOKEN`, `SERVICE_BUSY`), `requestId`, and `errors[]` of `{field, message}` for validation failures (`Problems.java:18-22`, `OpenApiConfiguration.java:23-32`). Every response, success or error, carries `X-Request-Id`.

### Who may call what (`SecurityConfiguration.java:31-43`)

| Rule | Paths |
| --- | --- |
| Public | `GET /actuator/health` and `/actuator/health/**` |
| Public | `POST /api/auth/register`, `POST /api/auth/verify-email` |
| Public | `GET` or `HEAD` for any path whose first segment is not `api`, `actuator`, `v3` or `error` (the website) |
| Public in the `dev` profile only | `/v3/api-docs` and `/v3/api-docs/**` |
| Error dispatch | Always permitted so the error body can render |
| Everything else | Denied: 401 `Sign in to continue.` (anonymous) or 403 `You do not have access to this.` |

## 4. Sequence diagrams (class level)

### 4.1 Register

```mermaid
sequenceDiagram
    participant C as AuthController
    participant R as RegistrationService
    participant E as EmailAddress
    participant B as HibpBreachedPasswords
    participant P as PasswordHasher
    participant T as TransactionTemplate
    participant U as UserRepository
    participant A as AuthEvents
    participant O as OutboxWriter

    C->>C: Bean validation (not null, max 1000)
    C->>R: register(email, password)
    R->>E: normalize(email)
    R->>R: validate: email ok, length 12..128
    R->>B: isBreached(password) (only if length ok)
    Note over R: any problem throws RequestValidationException (400)
    R->>P: hash(password) acquires permit (max 2, wait 2s)
    R->>T: executeWithoutResult(persist)
    T->>U: insertIfAbsent(id, email, hash) ON CONFLICT DO NOTHING
    T->>U: findByEmail(email)
    alt inserted == 1
        T->>A: record(user, SIGN_UP)
        T->>O: enqueueUnlessRecent(identity.verify-email, 5 min)
    else already verified
        T->>A: record(user, SIGN_UP_REPEAT_VERIFIED)
        T->>O: enqueueUnlessRecent(identity.already-registered, 5 min)
    else not verified
        T->>A: record(user, SIGN_UP_REPEAT_UNVERIFIED)
        T->>O: enqueueUnlessRecent(identity.verify-email, 5 min)
    end
    R-->>C: returns
    C-->>C: 202 MessageResponse
```

The hash and the HIBP call run before the transaction opens (`RegistrationService.java:53-55`), so no database connection is held during slow work.

### 4.2 Send verification email

```mermaid
sequenceDiagram
    participant S as OutboxPoller
    participant X as OutboxProcessor
    participant DB as outbox_events
    participant H as VerificationEmailHandler
    participant TR as AuthTokenRepository
    participant TC as TokenCodec
    participant TP as EmailTemplates
    participant SM as SmtpEmailSender

    S->>X: drain(50)
    loop up to 50 times, one event per transaction
        X->>DB: select ... where due ... for update skip locked limit 1
        alt no row
            X-->>S: stop
        else row found
            X->>H: handle(message)
            H->>H: load user; return if missing or already verified
            H->>TR: invalidateOpen(user, EMAIL_VERIFICATION)
            H->>TC: newToken(), hash(token)
            H->>TR: save(AuthToken, expires now + 30 min)
            H->>TP: verifyEmail(address, token)
            H->>SM: send(message)
            X->>DB: set published_at, clear last_error, commit
        end
    end
    Note over X,DB: On RuntimeException: rollback, then a new transaction runs recordFailure (attempts+1, backoff, maybe dead_at)
```

`AlreadyRegisteredEmailHandler` follows the same path but creates no token and only sends (`AlreadyRegisteredEmailHandler.java:31-33`).

### 4.3 Verify email

```mermaid
sequenceDiagram
    participant C as AuthController
    participant V as EmailVerificationService
    participant TC as TokenCodec
    participant TR as AuthTokenRepository
    participant U as UserRepository
    participant A as AuthEvents

    C->>V: verify(token) in one transaction
    V->>TC: looksValid(token)  (43 chars of A-Z a-z 0-9 _ -)
    alt not valid shape
        V-->>C: false
    else valid shape
        V->>TC: hash(token)
        V->>TR: consume(hash, EMAIL_VERIFICATION, now)
        alt rows updated != 1
            V->>A: record(null, EMAIL_VERIFICATION_REJECTED)
            V-->>C: false
        else 1
            V->>TR: findByTokenHash(hash)
            V->>U: markEmailVerified(userId, now)
            V->>A: record(userId, EMAIL_VERIFIED)
            V-->>C: true
        end
    end
    C-->>C: true: 204, false: 400 INVALID_TOKEN
```

A shape failure does not record an event; a database miss does (`EmailVerificationService.java:26-33`).

### 4.4 Request lifecycle and errors

```mermaid
sequenceDiagram
    participant Cl as Client
    participant F as RequestIdFilter
    participant S as Security filter chain
    participant M as MVC and controller
    participant X as ApiExceptionHandler

    Cl->>F: request
    F->>F: accept X-Request-Id if 8-64 of A-Za-z0-9-, else new UUID
    F->>S: set attribute, response header, MDC
    alt path not allowed
        S-->>Cl: 401 or 403 problem (written by SecurityConfiguration)
    else allowed
        S->>M: handle
        M-->>X: exception, if any
        X-->>Cl: problem with code and requestId
    end
    F->>F: remove MDC key
```

## 5. State and rules

### Limits and lifetimes

| Rule | Value | Source |
| --- | --- | --- |
| Password length | 12 to 128 (counted with `String.length()`) | `RegistrationService.java:23-24`, [ADR-0013](../adr/0013-password-hashing.md) |
| Email length | 3 to 254; local part at most 64 | `EmailAddress.java:10-14`, `V2__identity_signup.sql:13` |
| Request field size | 1000 characters per field | `AuthController.java:27-30` |
| Token | 32 random bytes, Base64URL, 43 characters | `TokenCodec.java:15-24` |
| Token storage | SHA-256, lowercase hex | `TokenCodec.java:31-34` |
| Token lifetime | 30 minutes | `VerificationEmailHandler.java:24`, [ADR-0010](../adr/0010-email-and-outbox.md) |
| One email per kind per account | 5 minutes | `RegistrationService.java:26`, [ADR-0010](../adr/0010-email-and-outbox.md) |
| Argon2id | salt 16 B, output 32 B, memory 19 MiB (19 x 1024 KiB), 2 iterations, parallelism 1 | `PasswordHasher.java:18-22`, [ADR-0013](../adr/0013-password-hashing.md) |
| Concurrent hashes | 2, fair semaphore, wait 2 s then 503 | `PasswordHasher.java:30-31` |
| 503 `Retry-After` | 2 seconds (fixed) | `ApiExceptionHandler.java:60` |
| HIBP timeout | 2 s connect and 2 s request; header `Add-Padding: true` | `HibpBreachedPasswords.java:28,46` |
| Request ID | 8 to 64 characters of `A-Za-z0-9-` | `RequestIdFilter.java:25` |
| Email message | address 254, subject 200, each body 100,000 characters; no line breaks in address or subject | `EmailMessage.java:8-10` |
| SMTP timeouts | connect 5 s, read 10 s, write 10 s | `application.yml:18-20` |
| Security event retention | 90 days (method exists, nothing calls it) | [ADR-0011](../adr/0011-identity-data-model.md), `AuthEvents.java:25-29` |

### Outbox retry numbers

| Setting | Default | Key | Source |
| --- | --- | --- | --- |
| Poll gap (fixed delay between runs) | 5 s | `devpath.outbox.poll-interval` | `OutboxProperties.java:10`, `OutboxPoller.java:26` |
| Events per poll | 50 | `devpath.outbox.batch-size` | `OutboxProperties.java:12` |
| Maximum attempts | 8 | `devpath.outbox.max-attempts` | `OutboxProperties.java:11` |
| Poller on or off | on | `devpath.outbox.poller-enabled` | `OutboxPoller.java:13` |

Backoff after a failure: `least(10 * 2^attempts, 3600)` seconds, where `attempts` is the count before this failure (`OutboxProcessor.java:106-110`). The event becomes dead when `attempts + 1 >= max-attempts`.

| Failure number | Wait before next try |
| --- | --- |
| 1 | 10 s |
| 2 | 20 s |
| 3 | 40 s |
| 4 | 80 s |
| 5 | 160 s |
| 6 | 320 s |
| 7 | 640 s |
| 8 | Dead, no more tries |

With the default of 8, the 1-hour cap in the formula is never reached (the largest wait is 640 s). It matters only if `max-attempts` is raised.

### Lifecycle states

```mermaid
stateDiagram-v2
    [*] --> Queued: enqueue
    Queued --> Done: handler ok (published_at set)
    Queued --> Queued: handler failed, attempts+1, next_attempt_at later
    Queued --> Dead: failed and attempts+1 >= 8 (dead_at set)
    Done --> [*]
    Dead --> [*]
```

```mermaid
stateDiagram-v2
    [*] --> Open: token saved
    Open --> Used: consumed by verify
    Open --> Retired: a newer token is issued
    Open --> Expired: 30 minutes pass
    Used --> [*]
    Retired --> [*]
    Expired --> [*]
```

"Retired" and "Used" both set `used_at`, so the database does not distinguish them (`AuthTokenRepository.java:21-25`). "Expired" is not a stored state; it is `expires_at <= now`.

### Configuration keys

| Key or environment variable | Purpose | Where |
| --- | --- | --- |
| `DATABASE_URL`, `DATABASE_USERNAME`, `DATABASE_PASSWORD` | Postgres. Required outside `dev`. | `application.yml:9-11` |
| `REDIS_URL` | Redis. Required outside `dev`. | `application.yml:14` |
| `SPRING_MAIL_HOST`, `_PORT`, `_USERNAME`, `_PASSWORD` | SMTP. Without a host no `EmailSender` bean exists. | `application.yml:16`, `SmtpEmailSender.java:22` |
| `DEVPATH_MAIL_FROM` | Sender address (`devpath.mail.from`). Startup fails if the sender exists and this is blank. | `SmtpEmailSender.java:32-34` |
| `DEVPATH_PUBLIC_BASE_URL` | Base for email links. Without it no `EmailTemplates` bean exists. | `EmailTemplates.java:11` |
| `devpath.hibp.base-url` | HIBP endpoint (default `https://api.pwnedpasswords.com/range/`) | `HibpBreachedPasswords.java:34` |
| `devpath.hashing.max-concurrent`, `devpath.hashing.wait` | Hash cap (2) and wait (`PT2S`) | `PasswordHasher.java:30-31` |
| `PORT` | HTTP port, default 8080 | `application.yml:30` |
| `POSTGRES_PORT`, `REDIS_PORT`, `MAILPIT_SMTP_PORT`, `MAILPIT_UI_PORT` | Local Compose port overrides | `compose.yaml`, `application-dev.yml` |
| `spring.profiles.default` = `api,worker` | Profiles when none are set. `bootRun` uses `api,worker,dev`. | `application.yml:5`, `backend/build.gradle.kts` |
| `NVD_API_KEY` | CI vulnerability scan | `backend/build.gradle.kts` |

Handlers look up `EmailSender` and `EmailTemplates` lazily through `ObjectProvider` (`VerificationEmailHandler.java:28-29`). An unconfigured server starts; each event then fails, retries and is dead-lettered with `last_error` set.

## 6. Concurrency and edge cases

| Situation | What happens | Why | Tested |
| --- | --- | --- | --- |
| Same address submitted again within 5 minutes | Always 202. No second email of that kind. | `enqueueUnlessRecent` count check | `RegistrationIT.repeatingSignUpDoesNotFloodAnInbox` |
| 12 simultaneous sign-ups for a new address | One user row, all get 202 | Unique index plus `ON CONFLICT DO NOTHING` | `RegistrationIT.simultaneousSignUpsCreateOneUser` |
| Simultaneous repeat sign-ups for an address that already exists | Not tested. Reading the code: the flood check is a count then an insert, not atomic, so two at the same instant could each queue one email. | `OutboxWriter.java:45-56` | No (see Open questions) |
| Same address, different casing or spaces | Treated as one address | `EmailAddress.normalize` | `EmailAddressTest.trimsAndLowercases` |
| Existing verified address | 202, hash unchanged, "already registered" email only | `persist` branch 2 | `RegistrationIT.existingAddressGetsTheSameAnswerAndNothingChanges` |
| Existing unverified address | 202, new verification email, older link stops working, new password ignored | `invalidateOpen` in handler | `EmailFlowIT.anUnverifiedRepeatGetsAFreshLinkAndTheOldLinkDies` |
| Empty or missing fields | 400 with `errors[]` | Bean validation and service rules | `RegistrationIT.missingFieldsAndMalformedBodiesGetProblems` |
| Line break in the email (header injection) | 400 on the email field | `EmailAddress` regex, `EmailMessage` | `RegistrationIT.badAddressesAreRejectedPerField` |
| Password of 500 or 2,000,000 characters | 4xx, rejected before hashing | Length check precedes hash | `RegistrationIT.hugePasswordsAreRejectedBeforeHashing` |
| Breached password | 400 on the password field | HIBP match | `RegistrationIT.breachedPasswordsAreRejected` |
| HIBP slow, down or non-200 | Sign-up continues, warning logged | Fails open | `HibpBreachedPasswordsTest` (three fail-open tests) |
| Many hashes at once | Excess wait 2 s, then 503 | Semaphore | `PasswordHasherTest.refusesWorkWhenSaturated...` (unit level only) |
| Two clicks on the same link at once | Exactly one 204, the rest 400 | `consume` is one atomic UPDATE | `RegistrationIT.aTokenCanOnlyBeUsedOnceWhenTwoRequestsRace` |
| Link used a second time | 400 `INVALID_TOKEN` | `used_at` set | `RegistrationIT.validTokenVerifiesTheEmailOnceOnly` |
| Expired or unknown token | Identical 400 body (apart from `requestId`) | One failure path | `RegistrationIT.expiredAndUnknownTokensLookTheSame` |
| Token of the wrong purpose | 400 | `purpose` in the UPDATE | `RegistrationIT.passwordResetTokensCannotVerifyAnEmail` |
| Malformed or 100,000-character token | 400, no database query for malformed shapes | `TokenCodec.looksValid`, `@Size` | `RegistrationIT.malformedTokens...`, `hugeAndMissingTokens...` |
| Mail server down | Rollback, retry with backoff, dead after 8 | Outbox | `EmailFlowIT.aFailedSendIsRetriedWithANewToken...`, `anEventIsDeadLettered...` |
| Mail server hangs | SMTP call gives up within the timeouts, counts as a failure | `spring.mail.properties` | `SmtpEmailSenderIT` |
| Two workers | Never take the same event | `FOR UPDATE SKIP LOCKED` | Not tested (single worker in tests) |
| Crash after SMTP accepts but before commit | Event stays queued and the email may be sent twice | At-least-once, [ADR-0010](../adr/0010-email-and-outbox.md) | No |
| Verification email for a user who verified meanwhile | Handler returns without sending | `user.isEmailVerified()` check | No |
| User row missing when the event runs | Handler returns, event marked done | `findById` empty | No |
| Event type with no handler | Fails, retried, dead-lettered | `IllegalStateException` | No |
| Free host asleep | Poller stops with the process; email waits | [ADR-0009](../adr/0009-demo-hosting.md) | n/a |
| Redis down | No effect today; nothing uses Redis | | n/a |

One detail to know: the handler runs, and the SMTP call is made, inside the claim transaction (`OutboxProcessor.java:73-96`). The claimed row stays locked and a database connection stays busy for the length of the send, at most the SMTP timeouts above. A failed send also rolls back the token created in that attempt (`EmailFlowIT.java:111-113`).

## 7. Security setup

| Control | Implementation |
| --- | --- |
| Deny by default | `anyRequest().denyAll()` last in the rule list (`SecurityConfiguration.java:43`). Tested: `ApplicationIT.everythingElseIsDeniedWithAProblem`, `FrontendServingIT.writesOutsideTheApiStayDenied` |
| Controllers only under reserved prefixes | `FrontendServingIT.everyControllerIsUnderAReservedPrefix`, because the website rule would otherwise expose a controller elsewhere |
| Stateless | `SessionCreationPolicy.STATELESS`, request cache off |
| CSRF | Spring CSRF tokens disabled. No cookie-based endpoint exists yet. The header and `Origin` check from [ADR-0012](../adr/0012-access-tokens-and-sessions.md) is not built. |
| Default user | `UserDetailsServiceAutoConfiguration` excluded, so no generated password (`application.yml:7`) |
| No stack traces | Catch-all returns a fixed message and logs the exception (`ApiExceptionHandler.java:70-74`). Tested: `ErrorFormatTest.unexpectedFailuresDoNotLeakDetails` |
| Secrets at rest | Password: Argon2id. Token: SHA-256. Neither raw value is in the database or outbox. Tested: `EmailFlowIT.theDatabaseNeverHoldsTheRawToken` |
| Logs | The SMTP failure log writes only the exception class name (`SmtpEmailSender.java:55`). Outbox failures log the exception with stack trace (`OutboxProcessor.java:99`) |
| Security events | `AuthEvents` stores user id and type only. No email, no secret |
| Email content | Substituted values are HTML-escaped; token is URL-encoded (`EmailTemplates.java:65-90`) |
| Outbound request | The HIBP host comes from configuration, never from user input (`HibpBreachedPasswords.java:20-22`) |

## 8. Error handling

| Exception | Raised by | Response | Handler |
| --- | --- | --- | --- |
| `MethodArgumentNotValidException` | `@Valid` on request bodies | 400, `detail` "Some fields are invalid.", `errors[]` from field errors | `ApiExceptionHandler.java:27-36` |
| `RequestValidationException` | `RegistrationService` | 400, `errors[]` from the violations | `ApiExceptionHandler.java:48-53` |
| `ServiceBusyException` | `PasswordHasher` | 503, code `SERVICE_BUSY`, `Retry-After: 2` | `ApiExceptionHandler.java:55-62` |
| Spring MVC standard exceptions (unreadable body, wrong method, wrong media type) | Spring | Their normal status (400, 405, 415), given `code` and `requestId` | `ResponseEntityExceptionHandler` via `handleExceptionInternal` (`ApiExceptionHandler.java:38-46`) |
| `AccessDeniedException`, `AuthenticationException` | Spring Security | Re-thrown to the security chain: 403 or 401 problem | `ApiExceptionHandler.java:65-68`, `SecurityConfiguration.java:50-53` |
| Any other `Exception` | Anywhere | 500, "Something went wrong on our side." | `ApiExceptionHandler.java:70-74` |
| Failure outside MVC (filter, error dispatch) | Container | Problem built from the status | `ProblemErrorController.java:20-27` |
| `EmailDeliveryException` | `SmtpEmailSender` | Never reaches a user. Caught by the outbox as a failed event. | `OutboxProcessor.java:97` |
| `IllegalArgumentException` from `EmailMessage` | `EmailTemplates` | Same: a failed outbox event | `OutboxProcessor.java:97` |

## 9. Tests

Backend tests run with JUnit 5 and Testcontainers. Integration tests use the `@IntegrationTest` annotation (`T/IntegrationTest.java`), which starts real Postgres 16 and Redis 7 containers (`T/TestcontainersConfiguration.java`) and **turns the poller off** (`devpath.outbox.poller-enabled=false`). Tests call `OutboxProcessor.drain` directly. The breach check is stubbed: any password starting with `breached-` counts as breached. Email is captured in memory.

| Behaviour | Test class |
| --- | --- |
| Health public, all else denied with a problem, Flyway tables, Redis reachable | `ApplicationIT` |
| Website served, SPA fallback, 404 for missing files, non-GET stays denied, controllers under reserved prefixes | `FrontendServingIT` |
| Committed OpenAPI file matches the app | `OpenApiContractIT` |
| Module boundaries | `ModularityTest` |
| Error shape: field list, malformed body, no leak, 405 | `platform/ErrorFormatTest` |
| Request ID accepted, replaced or generated | `platform/RequestIdFilterTest` |
| UUIDv7 version, order, uniqueness | `platform/ids/Uuid7Test` |
| Email address rules | `identity/EmailAddressTest` |
| Token creation, hashing, shape | `identity/TokenCodecTest` |
| Argon2id and saturation | `identity/PasswordHasherTest` |
| HIBP prefix only, padding, fail open | `identity/HibpBreachedPasswordsTest` |
| Sign-up and verify through HTTP, races, validation | `identity/RegistrationIT` |
| Outbox, retry, dead letter, token not stored raw, repeat sign-up emails | `identity/EmailFlowIT` |
| Message validation, templates, SMTP timeouts and delivery (Mailpit container) | `platform/mail/EmailMessageTest`, `EmailTemplatesTest`, `SmtpEmailSenderIT` |

**Not covered by any test (verified by search):** the 503 and `Retry-After` response mapping, `AuthEvents` content and `deleteOlderThanDays`, the `FOR UPDATE SKIP LOCKED` behaviour with two workers, and the real HIBP service.

## 10. Run and verify locally

Prerequisites: Docker Desktop running, JDK 25, Node 24, pnpm. Use Git Bash (`README.md`).

```bash
# 1. Start Postgres, Redis and Mailpit
docker compose up -d --wait

# 2. Start the app (profiles api, worker, dev)
cd backend && ./gradlew bootRun
```

In a second Git Bash window:

```bash
# 3. Sign up (expect HTTP 202)
curl -i -X POST http://localhost:8080/api/auth/register \
  -H "Content-Type: application/json" \
  -d '{"email":"YOUR_ADDRESS_HERE","password":"a-long-enough-passphrase"}'

# 4. Open the fake inbox, wait about 5 seconds for the poller, find the link
#    http://localhost:8025

# 5. Verify with the 43-character token from the link (expect 204)
curl -i -X POST http://localhost:8080/api/auth/verify-email \
  -H "Content-Type: application/json" \
  -d '{"token":"PASTE_TOKEN_HERE"}'

# 6. Same token again (expect 400 with code INVALID_TOKEN)

# 7. Look at the data
docker compose exec postgres psql -U devpath -d devpath \
  -c "select type, attempts, published_at, dead_at from outbox_events order by created_at;"
```

Sign-up without the frontend: the email link points to `http://localhost:5173/verify-email?token=...` in `dev`, and that page does not exist yet, so copy the token and call the API directly as in step 5.

If the app was started without `DEVPATH_PUBLIC_BASE_URL` and mail settings (not `dev`), events fail and are dead-lettered after 8 tries.

Run the checks:

```bash
cd backend && ./gradlew spotlessApply build      # lint, unit and integration tests, contract check
cd backend && ./gradlew test -Dopenapi.update=true   # after changing the API, regenerates docs/api/openapi.json
cd frontend && pnpm api:generate                     # regenerates frontend types
```

Local API docs (dev profile only): `http://localhost:8080/v3/api-docs`.

## 11. Extension points

| Next step | Where it plugs in |
| --- | --- |
| Password reset email | Add an `OutboxHandler` in `identity.account`, a type in `EmailTypes`, and use the existing `EmailTemplates.passwordReset` and `PASSWORD_RESET` purpose. Retire open tokens the same way as verification. |
| Any new background job | Implement `OutboxHandler` (`type()`, `handle()`), write with `OutboxWriter.enqueue`. Make the handler safe to run twice. |
| Login and sessions | New controller methods in `AuthController` or a sibling in `identity.web`; open them in `SecurityConfiguration` and add a test per path. New tables get their own Flyway migration (`V3__...`). Reuse `PasswordHasher.matches`. |
| Security events with IP and device | Extend `AuthEvents.record` to fill `ip` and `user_agent`. [ADR-0016](../adr/0016-device-labels-and-client-ip.md) defines the IP rule. |
| 90-day event cleanup | Call `AuthEvents.deleteOlderThanDays(90)` from a scheduled job. The mechanism is undecided ([ADR-0011](../adr/0011-identity-data-model.md)). |
| Throttling and sign-up limits | Redis is already connected (`spring-boot-starter-data-redis`); [ADR-0015](../adr/0015-login-throttling.md) defines the counters. |
| Different email provider | Set `SPRING_MAIL_*`. Or add another `EmailSender` implementation. |
| Different breach source | Implement `BreachedPasswords`. |
| Real-time features (Slice 2) | Redis pub/sub; not started. |
| Scheduled jobs (Slice 4) | A simple scheduler beside the Postgres outbox; no Redis Streams ([ADR-0028](../adr/0028-ai-without-api-keys.md)). |

Rules to keep ([ADR-0017](../adr/0017-pull-request-scope.md), `CLAUDE.md`): one concern per PR, contract changes ship with the backend PR, schema changes need an ADR first.

## 12. Dependencies in use

From `backend/build.gradle.kts`: Spring Boot starters (actuator, data-jpa, data-redis, flyway, mail, security, validation, webmvc), Flyway Postgres, Spring Modulith, springdoc-openapi 3.2.1, BouncyCastle 1.87 (for Argon2id, [ADR-0013](../adr/0013-password-hashing.md)), Postgres driver. Tests add Testcontainers (Postgres and generic Redis container) and Spring test starters.

## 13. Open questions

Numbers 1 to 6 repeat those in the HLD. Items 7 to 12 are specific to this document.

1. **`api` profile is not enforced** (`OutboxPoller.java:12` is the only profile binding). See [ADR-0003](../adr/0003-build-layout-and-processes.md).
2. **Names differ across documents.** Plural table names in code and ADR-0006; singular in ADR-0011 and the spec. The spec's outbox lists `dead`, the migration has `dead_at`, `last_error`, `aggregate_id`.
3. **Unverified repeat sign-up has no ADR** (`RegistrationService.java:84-87`).
4. **Render health path** `/actuator/health/liveness` is in the README, but no code enables health probes and no test covers it.
5. **`Retry-After` is fixed at 2 seconds** and not in any ADR.
6. **Sign-up has no per-IP limit.** [ADR-0014](../adr/0014-identity-endpoints.md) defers limits to PR 3.
7. **Missing `version` column on `auth_events` and `outbox_events`.** The spec says "every mutable row carries version". `outbox_events` is updated in place but has no `version`. [ADR-0011](../adr/0011-identity-data-model.md) says `version` is on mutable rows. Unclear whether the outbox is exempt.
8. **Anonymous writes to `auth_events`.** Every failed verification with a well-formed token inserts an `EMAIL_VERIFICATION_REJECTED` row with no user (`EmailVerificationService.java:32`). An anonymous caller can grow the table. The 90-day cleanup is not scheduled, and no per-IP limit exists. This is a security-relevant trade-off for the owner to decide.
9. **Non-atomic flood check** under simultaneous repeat sign-ups for an existing address (section 6). Impact is at most a few extra emails; each verification email still invalidates the previous token.
10. **SMTP inside the claim transaction** holds a row lock and a connection during the send (section 6). Fine for one worker and low volume; worth a decision before heavier use.
11. **Password length counts UTF-16 units**, not characters (`RegistrationService.java:63`). A password with emoji counts double. The 128 maximum still bounds hashing work.
12. **`users.locked_until` is mapped but unused**, awaiting [ADR-0015](../adr/0015-login-throttling.md) work.
