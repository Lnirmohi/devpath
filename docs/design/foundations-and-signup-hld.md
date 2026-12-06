# Foundations and Sign-up: High-Level Design

- **Covers:** everything built so far in Slice 0 (foundations) and Slice 1 step 1 (sign-up and email verification).
- **Status:** describes the code on `main` at commit `1b50a0b`. Login, sessions, password reset and the sign-up screens are **not built yet**.
- **Companion:** [`foundations-and-signup-lld.md`](foundations-and-signup-lld.md) (class-level detail).
- **Sources:** each claim cites the code or an ADR. Anything I could not confirm is listed under [Open questions](#open-questions).

## 1. Summary

DevPath is a web app that helps a developer take a side project from idea to release. Before it can do that, people need accounts. This design covers the groundwork (a server, a database, a safe default for who may do what) and the first account feature: signing up and proving that the email address really belongs to you.

Two ideas shape it. First, the server never reveals whether an email is already registered, so nobody can use the sign-up form to find out who has an account. Second, slow jobs such as sending email are not done while the user waits. They are written to a "to-send tray" and a background worker sends them, retrying if something goes wrong.

## 2. Real-world analogies

| Idea | Analogy |
| --- | --- |
| Deny by default | A building where every door is locked. A door opens only if someone wrote it on the approved list and tested it. |
| Sign-up gives the same answer for everyone | A receptionist who always says "if you are on the list, we will post you a letter", whether or not you are. |
| Email verification link | A letter posted to the address on the form. Only the real owner can open it. |
| Outbox | A to-send tray on a desk. You drop the letter in and carry on. A clerk empties the tray every few seconds. |
| Retry with backoff | The clerk finds the post office closed. They try again in 10 seconds, then 20, then 40, and so on. After 8 failed tries the letter goes into a "could not deliver" box. |
| Hashing a password | A meat grinder. You can turn a steak into mince, but you cannot turn mince back into a steak. To check a password, grind the attempt and compare the mince. |
| Argon2id | A deliberately slow, memory-hungry grinder, so a thief with millions of guesses still crawls. |
| Breached-password check | Asking a security desk "is this password on the stolen-passwords list?" without telling them the password. You only read out the first 5 characters of a scrambled version. |
| Single-use link | A ticket that is torn when you enter. A second person with a copy is turned away. |
| Request ID | A tracking number on every parcel, so a support person can find exactly what happened to yours. |

## 3. Goals and non-goals

**Goals**

- One deployable application that can run as an API and as a background worker ([ADR-0003](../adr/0003-build-layout-and-processes.md)).
- Every endpoint locked unless deliberately opened ([ADR-0008](../adr/0008-security-default-and-observability.md)).
- Every error has the same shape and a request ID ([ADR-0005](../adr/0005-api-conventions.md)).
- Sign-up that does not reveal which emails exist ([ADR-0014](../adr/0014-identity-endpoints.md)).
- Passwords stored safely and checked against known breaches ([ADR-0013](../adr/0013-password-hashing.md)).
- Email that is sent reliably without slowing the request ([ADR-0010](../adr/0010-email-and-outbox.md)).

**Non-goals (not built yet)**

- Login, refresh tokens, logout, device list, password reset, login throttling ([ADR-0014](../adr/0014-identity-endpoints.md) PRs 2 to 4).
- Any screen for sign-up or verification (the frontend has only a home page and a not-found page).
- Redis features. Redis is connected but nothing uses it yet.
- Workspaces, projects, AI and GitHub (later slices, see [spec](../spec.md)).

## 4. Big picture

```mermaid
flowchart LR
    User["Person in a browser"] -->|"HTTPS"| App

    subgraph App["DevPath application (one Spring Boot program)"]
        direction TB
        Web["Web part: serves the website and the API"]
        Worker["Worker part: empties the to-send tray"]
    end

    Web -->|"read and write"| PG[("Postgres: all saved data")]
    Worker -->|"read and write"| PG
    Worker -->|"SMTP"| Mail["Email server (Mailpit locally)"]
    Web -.->|"asks about password, 5 chars only"| HIBP["Breached-password service"]
    App -.->|"connected, not used yet"| Redis[("Redis")]
```

**Walkthrough.** A person opens the website, which the same program serves. When they sign up, the web part checks the form, asks the breached-password service about the password, scrambles the password, and saves the new account together with a "send verification email" note in the to-send tray. All of that happens in one database step. The worker part wakes every 5 seconds, takes one note from the tray, creates a one-time link, and hands the email to the mail server. In local development the mail server is Mailpit, a fake inbox you can open in a browser. Redis is plugged in for later features such as login throttling, but today nothing reads or writes it.

Hosting (from [ADR-0001](../adr/0001-local-dev-setup.md) and [ADR-0009](../adr/0009-demo-hosting.md)):

| Where | Postgres | Redis | App | Email |
| --- | --- | --- | --- | --- |
| Your machine | Docker Compose | Docker Compose | `./gradlew bootRun` | Mailpit in Compose |
| Automated tests | Testcontainers | Testcontainers | In the test | Captured in memory |
| Demo | Neon | Upstash | Render (one Docker service) | Not chosen yet (Brevo or Resend) |

## 5. Main parts

| Part | What it does in plain words | Talks to |
| --- | --- | --- |
| Frontend | The website people see. Today only a home page and a not-found page. | The API |
| Request ID filter | Stamps every request with a tracking number. | Every request |
| Security gate | Refuses everything except a short approved list. | Every request |
| Error formatter | Turns any failure into one standard, safe message. | The web part |
| Auth controller | The two sign-up doors: "register" and "verify email". | Registration and verification services |
| Registration service | Checks the form, scrambles the password, saves the account, queues the email. | Password hasher, breach checker, database, outbox |
| Password hasher | Scrambles passwords, at most 2 at a time. | Registration service |
| Breach checker | Asks the Have I Been Pwned service whether a password is known. | Internet (third party) |
| Verification service | Accepts the link's token and marks the email as verified. | Database |
| Outbox writer | Drops a note into the to-send tray inside the same database step as the change. | Database |
| Outbox processor and poller | Every 5 seconds takes notes from the tray, runs the matching job, retries on failure. | Database, email handlers |
| Email handlers | Create the one-time link and build the email. | Database, email sender |
| Email sender | Hands a finished email to the SMTP server. | Mail server |
| Postgres | Stores accounts, link tokens, security events and the tray. | Everything above |

## 6. Key flows

### 6.1 Sign up

**What the user sees.** They enter an email and a password and press the button. They see "If this address can be registered, we have sent an email to it." The wording is the same in every case. If the form has a problem (bad email, password too short, too long, or found in a breach) they see which field is wrong.

**What happens behind the scenes.**

1. The server checks the email shape and the password length (12 to 128 characters).
2. It asks the breach service about the password. If that service is slow or down, sign-up goes ahead and a warning is logged.
3. It scrambles the password (the slow step, outside any database step).
4. In one database step it tries to add the account.
   - **New address:** the account is created (unverified) and a "verify email" note goes in the tray.
   - **Address already verified:** nothing changes. An "you already have an account" note goes in the tray.
   - **Address exists but unverified:** a fresh "verify email" note goes in the tray. The password just typed is thrown away.
5. A note is skipped if the same kind of note for the same account was queued in the last 5 minutes. This stops anyone using the form to flood a person's inbox.
6. The worker later sends the email.

```mermaid
sequenceDiagram
    actor U as Person
    participant W as Web part
    participant H as Breach service
    participant DB as Postgres
    participant K as Worker
    participant M as Mail server

    U->>W: Sign up with email and password
    W->>W: Check email and password length
    W->>H: First 5 chars of scrambled password
    H-->>W: List of matches (or timeout, then carry on)
    W->>W: Scramble password (Argon2id)
    W->>DB: One step: add account, record event, add to-send note
    W-->>U: 202 "check your email" (same for everyone)
    loop every 5 seconds
        K->>DB: Take the next due note
        K->>DB: Create one-time token (store only its hash)
        K->>M: Send email with the link
        K->>DB: Mark note done
    end
    M-->>U: Email with link
```

### 6.2 Verify the email

**What the user sees.** They open the email and click the link. The link opens a page on the website, which sends the token to the server. On success the email is confirmed. On any problem they see one message: "This link is invalid or has expired." (The page itself is not built yet; see [Limitations](#10-limitations-and-what-comes-next).)

**What happens behind the scenes.**

1. The server rejects anything that cannot be a token without touching the database.
2. It scrambles the token (SHA-256) and looks for an unused, unexpired, matching row in a single database command that also marks it used. If two people click at once, only one wins.
3. It stamps the account as verified and records a security event.
4. A wrong, expired, reused or malformed token all give the same answer, so an attacker learns nothing.

```mermaid
sequenceDiagram
    actor U as Person
    participant F as Website page
    participant W as Web part
    participant DB as Postgres

    U->>F: Click link in email
    F->>W: Send the token
    W->>W: Does it look like a token?
    W->>DB: Mark matching unused, unexpired token as used
    alt token was good
        W->>DB: Stamp account verified, record event
        W-->>F: 204 done
    else anything else
        W-->>F: 400 "invalid or expired"
    end
```

### 6.3 Sending email (the to-send tray)

**What the user sees.** Nothing directly. The email arrives a few seconds after sign-up. If the mail server is down it arrives later, or not at all after 8 failed tries.

**What happens behind the scenes.**

1. The worker opens a database step and takes the oldest due note. The database lock `FOR UPDATE SKIP LOCKED` means two workers can never take the same note.
2. The matching handler runs inside that same step. It issues a **new** token, retires any older unused one, and sends the email.
3. Success: the note is marked done and the step commits.
4. Failure: the whole step is undone (so no half-made token remains). The note is rescheduled 10 seconds later, doubling each time up to 1 hour. After the 8th failure it is marked dead and never retried.

```mermaid
sequenceDiagram
    participant K as Worker
    participant DB as Postgres
    participant M as Mail server

    K->>DB: Begin, lock next due note
    K->>DB: Retire old token, save new token hash
    K->>M: Send email
    alt sent
        K->>DB: Mark note done, commit
    else failed
        K->>DB: Roll back
        K->>DB: Attempts +1, retry later (10s, 20s, 40s ...) or mark dead
    end
```

## 7. Key decisions

| Decision | Reason | ADR |
| --- | --- | --- |
| One program with `api` and `worker` roles | Cheap to host and run; one codebase | [0003](../adr/0003-build-layout-and-processes.md) |
| Every path denied unless listed | Nothing is exposed by accident | [0008](../adr/0008-security-default-and-observability.md) |
| Errors use the RFC 9457 "problem" format plus `code` and `requestId` | One standard shape for the frontend to read | [0005](../adr/0005-api-conventions.md) |
| IDs are UUIDv7 and table names are plural | Hard to guess in sequence, roughly time-ordered | [0006](../adr/0006-database-conventions.md) |
| Frontend served by the same program as the API | The refresh cookie (later) needs same-site; one cheap service | [0009](../adr/0009-demo-hosting.md) |
| Email via SMTP, queued in a Postgres outbox | Reliable, no extra Redis cost, easy to switch provider | [0010](../adr/0010-email-and-outbox.md) |
| Outbox rows hold ids only; the worker makes the token | A live secret never sits in a table | [0010](../adr/0010-email-and-outbox.md) |
| Identity tables, one shared `auth_tokens` table | One expiry and single-use rule for all link types | [0011](../adr/0011-identity-data-model.md) |
| Argon2id with 19 MiB, at most 2 at once | OWASP minimum strength, safe on a 512 MB server | [0013](../adr/0013-password-hashing.md) |
| Fail open if the breach service is down | A third-party outage must not stop sign-up | [0013](../adr/0013-password-hashing.md) |
| Sign-up always answers 202 | Does not reveal who has an account | [0014](../adr/0014-identity-endpoints.md) |
| Link opens a page that POSTs the token | Email scanners that open links cannot use the token up | [0014](../adr/0014-identity-endpoints.md) |
| One concern per pull request | Reviewable changes | [0017](../adr/0017-pull-request-scope.md) |

## 8. Security and failure behaviour

| What can go wrong | What the system does |
| --- | --- |
| Someone probes sign-up to learn who has an account | Same answer, same wording and similar work for new and existing addresses. The existing-address owner gets a different email. |
| A weak or stolen password is chosen | Rejected if shorter than 12, longer than 128, or found in the breach list. |
| Many sign-ups at once try to exhaust server memory | Only 2 password scrambles run at once. A third waits up to 2 seconds, then gets "503 busy, try again". |
| Someone floods a victim's inbox through the form | At most one email of each kind per account every 5 minutes. |
| A link is guessed | Tokens are 256 random bits. Only a hash is stored. |
| A link is stolen later | It expires after 30 minutes and works once. |
| A person with database access reads it | Passwords and tokens are stored only as hashes. The outbox holds ids, never links. |
| The breach service is down or slow | After 2 seconds sign-up continues and a warning is logged. This is a known, accepted risk. |
| The mail server is down | The note is retried with growing delays. After 8 tries it is marked dead. Nobody is told today (see Limitations). |
| The worker crashes after sending | The step rolls back and the email may be sent again. The design accepts "at least once" delivery. |
| A bug raises an unexpected error | The user sees "Something went wrong on our side." No stack trace or detail leaks. |
| Someone calls an unlisted path | 401 "Sign in to continue." in the standard error format. |
| The free host goes to sleep | The worker pauses too, so email waits until the app wakes up. |

## 9. Glossary

| Term | Meaning |
| --- | --- |
| API | The part of the server that programs (here, the website) talk to. |
| Argon2id | A password-scrambling method that is deliberately slow and memory-hungry. |
| At-least-once delivery | A job may run twice after a crash, but is never lost. |
| Backoff | Waiting longer after each failure before trying again. |
| BouncyCastle | A code library that supplies the cryptography Argon2id needs. |
| Breached password | A password that appears in lists of leaked passwords. |
| Dead-lettering | Giving up on a job after too many failures and parking it for a human. |
| Docker Compose | A tool that starts the local Postgres, Redis and Mailpit with one command. |
| Flyway | A tool that applies numbered database changes (migrations) in order. |
| Hash | A one-way scramble of a value. You cannot get the original back. |
| HIBP | "Have I Been Pwned", the public breached-password service. |
| Idempotent | Doing it twice has the same effect as doing it once. |
| JWT | A signed token that proves who you are for a short time. Planned for login (ADR-0012), not built yet. |
| k-anonymity | Sending only a small part of a hash so the service cannot tell which password you asked about. |
| Migration | One numbered database change file. |
| Modular monolith | One program split into clearly separated parts (modules) with enforced boundaries. |
| Mailpit | A fake email server for local use that shows sent mail in a web page. |
| Neon, Upstash, Render | Hosted Postgres, hosted Redis and the application host used for the demo. |
| Optimistic locking | Each row has a `version`. A change with an out-of-date version is refused. |
| Outbox (transactional) | A table of "work to do" saved in the same database step as the change that caused it. |
| Postgres | The database that holds all data. |
| Problem Details (RFC 9457) | A standard JSON shape for errors. |
| Profile | A named setting that switches parts of the app on or off (`api`, `worker`, `dev`). |
| Redis | A fast in-memory store. Connected, not used yet. |
| Request ID | A unique tracking number attached to one request, shown in logs and errors. |
| SMTP | The standard protocol for sending email. |
| `SKIP LOCKED` | A Postgres option that lets several workers share a queue without taking the same row. |
| Spring Boot / Spring Security / Spring Modulith | The Java framework, its security layer, and its tool for enforcing module boundaries. |
| TLS | Encryption of data in transit (the padlock in the browser). |
| Token | A random one-time value, here sent in the email link. |
| Transaction | A group of database changes that all succeed or all roll back. |
| UUIDv7 | A unique id that also sorts by creation time. |

## 10. Limitations and what comes next

**Not built yet**

- Sign-up, verify, sign-in and forgot-password pages. The email already links to `/verify-email`, `/sign-in` and `/forgot-password`, which do not exist in the frontend ([`AppRoutes.tsx:9-10`](../../frontend/src/app/AppRoutes.tsx)).
- Login, refresh, logout, sessions list, password reset ([ADR-0014](../adr/0014-identity-endpoints.md) PRs 2 to 5).
- Rate limits beyond the 5-minute email rule, and login throttling ([ADR-0015](../adr/0015-login-throttling.md)).
- Client IP and device labels in security events ([ADR-0016](../adr/0016-device-labels-and-client-ip.md)). The columns exist but are empty.
- A demo email provider and a domain, so demo email may land in spam ([ADR-0010](../adr/0010-email-and-outbox.md)).

**Known gaps recorded in ADRs**

- Nobody is alerted when an email is dead-lettered ([ADR-0010](../adr/0010-email-and-outbox.md)).
- Unverified accounts are never cleaned up ([ADR-0014](../adr/0014-identity-endpoints.md)).
- Security events must be deleted after 90 days, but no job does it yet ([ADR-0011](../adr/0011-identity-data-model.md)).

**Next:** Slice 1 step 2, login, refresh and logout (access tokens and sessions, [ADR-0012](../adr/0012-access-tokens-and-sessions.md)).

## Open questions

These are places where the code, an ADR or the spec disagree, or I could not verify something. I did not guess.

1. **`api` profile is not enforced.** [ADR-0003](../adr/0003-build-layout-and-processes.md) says code must be bound to its profile. Only the poller is bound (`OutboxPoller.java:12`, worker). No class is bound to `api`, so a worker-only process would still serve HTTP.
2. **Table and column names differ across documents.** Code and [ADR-0006](../adr/0006-database-conventions.md) use plural names (`auth_tokens`, `auth_events`, `outbox_events`). [ADR-0011](../adr/0011-identity-data-model.md) and the spec use singular for `auth_token`, `auth_event`, `outbox_event`. The spec's outbox has `dead` and no `last_error` or `aggregate_id`; the migration has `dead_at`, `last_error` and `aggregate_id`.
3. **Unverified repeat sign-up behaviour has no ADR.** The code sends a fresh verification link and discards the new password (`RegistrationService.java:84-87`). [ADR-0014](../adr/0014-identity-endpoints.md) only describes the already-registered case.
4. **Render health check path.** The README names `/actuator/health/liveness`. Nothing in the code or `application.yml` enables health probes, and the only test hits `/actuator/health` (`ApplicationIT.java:28`). I could not confirm the liveness path exists on Render.
5. **Retry-After is fixed at 2 seconds** (`ApiExceptionHandler.java:60`), separate from the configurable hashing wait. Not in any ADR.
6. **Sign-up rate limits.** [ADR-0014](../adr/0014-identity-endpoints.md) says limits arrive in PR 3. Today only the 5-minute per-account email rule and the 2-hash cap exist; there is no per-IP limit on sign-up.
