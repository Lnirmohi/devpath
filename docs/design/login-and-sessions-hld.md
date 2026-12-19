# Login and Sessions: High-Level Design

- **Covers:** Slice 1 step 2a: signing in, the short-lived access token, the refresh cookie, the sessions table, and the guard on cookie endpoints.
- **Status:** describes the login work merged in PR #10, as on `main` at commit `19f1aec`. Refresh, logout, the sessions list, password reset and all login screens are **not built**. 
- **Companions:** [`login-and-sessions-lld.md`](login-and-sessions-lld.md) (class-level detail). Sign-up and the groundwork are in [`foundations-and-signup-hld.md`](foundations-and-signup-hld.md); this document does not repeat them.
- **Sources:** every claim cites the code or an ADR. Anything I could not confirm is under [Open questions](#open-questions).

## 1. Summary

After signing up and confirming their email, a person needs to sign in. This design covers that first step: checking the password, then handing the browser two things that prove who it is.

- A **pass** (the access token) that works for 10 minutes. The page keeps it in memory and shows it on every request.
- A **renewal card** (the refresh token) that the browser stores in a locked cookie that page scripts cannot read. It will be used to get a new pass when the old one runs out. Using it is **not built yet**.

Three ideas shape the design.

1. **Every failed login looks identical.** An unknown email, a wrong password, an unverified account and a locked account all get the same answer, so nobody can use the login form to find out who has an account.
2. **The renewal card is protected twice.** The cookie is marked so that scripts cannot read it and other sites cannot send it. On top of that, the server refuses any request to the cookie endpoints that lacks a special header or comes from an unexpected website.
3. **The server keeps no memory of passes.** A pass is a signed note that the server can check without looking anything up. That keeps requests fast, at the price that a pass cannot be cancelled early.

## 2. Real-world analogies

| Idea | Analogy |
| --- | --- |
| Access token | A day-pass wristband at a festival. Staff glance at it and wave you through. It stops working after 10 minutes. |
| Refresh token | The receipt you keep in a locked pocket. Later you can swap it for a fresh wristband. Each swap gives you a new receipt and voids the old one. |
| Signing the token | A wax seal. Anyone can read the note, but only the office with the seal can make a note that passes inspection. |
| Same answer for every failure | A bank clerk who says "those details don't match our records" whether the account is missing or the PIN is wrong. |
| Decoy hash | The clerk goes through the same motions for a fake account, so you cannot tell from the delay that it didn't exist. |
| Session | One row in a guest book per device you signed in on: "Chrome on Windows, signed in at 10:02". |
| CSRF header and Origin check | A security desk that only accepts forms handed in at its own counter, with the right stamp. A form pushed through the letterbox by a stranger (another website) is refused. |

## 3. Goals and non-goals

**Goals**

- Sign in with email and password. Only verified, unlocked accounts get in.
- Reveal nothing about which emails exist (QuietLogin).
- Keep the long-lived secret out of reach of page scripts and of other websites.
- Record every sign-in as a device session the user will be able to see and end later.
- Record security events (success and failure) without storing emails or passwords.

**Non-goals in this step**

- Refreshing the pass, logging out, listing or ending sessions (next backend PR).
- Slowing down password guessing (rate limits and throttling, ADR-0015, a later PR).
- Password reset, the active-devices screen, and all frontend screens.
- Cancelling a pass before its 10 minutes are up (planned for Slice 2, ADR-0012).
- Recording the client's IP address (blocked until Render's header is verified, ADR-0016).

## 4. Big picture

```mermaid
flowchart LR
    B["Browser"] -->|"POST /api/auth/login<br/>+ CSRF header + Origin"| API
    B -->|"GET /api/auth/me<br/>Authorization: Bearer pass"| API
    subgraph API["API process"]
        G["Cookie guard"] --> C["AuthController"]
        BT["Bearer-token check"] --> C
        C --> L["LoginService"]
        L --> H["PasswordHasher"]
        L --> S["SessionService"]
        S --> T["AccessTokens<br/>(signs the pass)"]
    end
    L --> DB[("Postgres:<br/>users, auth_sessions,<br/>refresh_tokens, auth_events")]
    S --> DB
```

Every request first passes the security layer. For the three cookie endpoints (login, refresh, logout) the **cookie guard** runs. For other protected endpoints the **bearer-token check** verifies the signature and expiry of the pass. Nothing is looked up in a database to check a pass.

## 5. Main parts

| Part | What it does in plain words | Talks to |
| --- | --- | --- |
| Cookie guard | Refuses login, refresh and logout requests that lack the stamp (`X-DevPath-CSRF: 1`) or come from a website we do not recognise. | Security layer |
| Bearer-token check | Reads the pass, checks the seal and the expiry, and tells the controller who is calling. Ignored on POSTs under `/api/auth/` so an old pass cannot block signing in. | Spring Security |
| `AuthController` | Receives requests, returns the answer, sets the cookie. | Services |
| `LoginService` | Decides whether the password is right and the account may sign in. | Hasher, sessions, users |
| `PasswordHasher` | Slowly scrambles and compares passwords. Shared with sign-up. | None |
| `SessionService` | Creates the guest-book row and the renewal card, and asks for a pass. | Database, `AccessTokens` |
| `AccessTokens` | Writes and seals the 10-minute pass. | Signing key |
| `DeviceLabel` | Turns the browser's self-description into "Chrome on Windows". Decoration only. | None |
| Postgres tables | `auth_sessions` (one row per device), `refresh_tokens` (hashed renewal cards), `auth_events` (security log). | Services |

## 6. Key flows

### 6.1 Sign in

**What the user sees:** they enter an email and password and press Sign in. Either they are in, or they see "Invalid email or password."

**Behind the scenes**

```mermaid
sequenceDiagram
    participant B as Browser
    participant G as Cookie guard
    participant C as AuthController
    participant L as LoginService
    participant D as Postgres
    B->>G: POST /api/auth/login (header + Origin)
    alt stamp or origin missing or wrong
        G-->>B: 403
    else allowed
        G->>C: pass on
        C->>L: login(email, password, user agent)
        L->>D: look up the user by email
        L->>L: check the password against the real hash,<br/>or against a decoy hash if no such user
        alt any failure
            L->>D: log LOGIN_FAILED (only if the user exists)
            L-->>C: invalid credentials
            C-->>B: 401 "Invalid email or password."
        else success
            L->>D: one transaction: save session,<br/>save hashed refresh token, log LOGIN
            L-->>C: pass + renewal card
            C-->>B: 200 {pass, expiresIn: 600, user}<br/>+ Set-Cookie: renewal card
        end
    end
```

Step by step:

1. The cookie guard checks the stamp and the website. Failing either gives a 403 before any password is looked at.
2. The email is tidied (trimmed, lower-cased) and looked up.
3. The password is checked. If there is no such user, it is checked against a **decoy** so the time taken is the same.
4. A sign-in succeeds only if the password matches, the email is verified and the account is not locked. Otherwise the answer is the same 401.
5. On success, a session row and a hashed renewal card are saved together, and a pass is made.
6. The browser gets the pass in the response body and the renewal card as a cookie that scripts cannot read.

### 6.2 Using the pass

The browser sends `Authorization: Bearer <pass>`. The server checks the seal, the issuer and the expiry. If they are fine, the request goes ahead; otherwise the answer is 401. `GET /api/auth/me` returns the user's id, email and whether the email is verified.

### 6.3 The cookie guard

```mermaid
flowchart TD
    R["POST to login, refresh or logout"] --> H{"Header X-DevPath-CSRF<br/>is exactly 1?"}
    H -- no --> X["403"]
    H -- yes --> O{"Origin matches an<br/>allowed website?"}
    O -- no --> X
    O -- yes --> OK["continue"]
```

A missing `Origin`, the text `null`, and look-alikes such as `http://localhost:5173.evil.example` are all refused. If no allowed website is configured at all, everything is refused.

## 7. Key decisions

| Decision | Reason | ADR |
| --- | --- | --- |
| 10-minute signed pass, kept in memory only | No lookup per request; nothing in browser storage for scripts to steal | [0012](../adr/0012-access-tokens-and-sessions.md) |
| Renewal card: random value, stored only as a hash, cookie `__Secure-refresh`, path `/api/auth` | A leaked database cannot be replayed; scripts cannot read it | 0012 |
| Renewal card lasts 30 days from issue, renewed on use | Active devices stay signed in; idle ones expire | [0018](../adr/0018-session-lifetime-csrf-and-login-rules.md) |
| Custom header plus Origin check, no CSRF tokens | Two independent checks on top of `SameSite=Strict`; fewer moving parts | 0012, 0018 |
| Unverified account gets the generic 401 | Does not reveal that the account exists | 0018 |
| No cancel-list for passes | Avoids a Redis read per request on the free Upstash plan | 0012 |
| Hand-written device labels, no IP stored yet | No new dependency; Render's IP header is unverified | [0016](../adr/0016-device-labels-and-client-ip.md) |
| Argon2id passwords, at most 2 hashes at once | Memory-hard; fits a 512 MB demo instance | [0013](../adr/0013-password-hashing.md) |

## 8. Security and failure behaviour

| What could go wrong | What the system does |
| --- | --- |
| Someone probes which emails exist | Same 401 body for every failure; a decoy password check keeps timing alike |
| A password is guessed | Not slowed yet. Only the 2-at-once hashing limit applies. Rate limits come in the next-but-one PR (ADR-0015) |
| A malicious website makes the browser call login or logout | Refused: the stamp header cannot be added cross-site without a permission check that this API never grants, and the Origin must match |
| Page script tries to steal the renewal card | The cookie is `HttpOnly`, so scripts cannot read it |
| The database leaks | Only hashes of renewal cards are stored, and passwords are Argon2id hashes |
| A pass is forged or altered | The seal check fails and the answer is 401 (tested) |
| The signing key is missing in production | The app refuses to start, rather than running with a weak or random key |
| An old pass is sent on a login request | Ignored, so a tab with an expired pass can still sign in |
| Many logins at once | The hasher allows 2 at a time; extra requests wait up to 2 seconds, then get 503 with `Retry-After` (ADR-0013) |
| The user is deleted while holding a pass | `GET /api/auth/me` returns 401 |

## 9. Glossary

Terms already defined in the [sign-up glossary](foundations-and-signup-hld.md#9-glossary) (Argon2id, hash, JWT, transaction, and so on) are not repeated except where this design changes their meaning.

| Term | Meaning |
| --- | --- |
| Access token | The 10-minute pass. A JWT: a signed note naming the user and the session. |
| Bearer token | A token sent in the `Authorization: Bearer ...` header. Whoever holds it is treated as the user. |
| Claim | One fact inside a JWT, such as who it is for (`sub`) or when it expires (`exp`). |
| Cookie flags | `HttpOnly` (scripts cannot read it), `Secure` (only over HTTPS), `SameSite=Strict` (not sent from other sites), `Path` (which addresses receive it). |
| CSRF | A trick where a malicious site makes your browser send a request you did not intend, using your cookies. |
| Decoy hash | A throwaway password hash checked when the email is unknown, so timing does not give it away. |
| Device label | Text such as "Chrome on Windows", guessed from the browser's User-Agent. Decoration only. |
| HS256 | The signing method used: one shared secret both makes and checks the seal. |
| `kid` | A label in the token header naming which key sealed it, so keys can be changed later. |
| Origin (header) | The website a request came from, added by the browser. |
| QuietLogin | The project's name for "login reveals nothing about which emails exist". |
| Refresh token | The renewal card. Stored hashed; sent only as a cookie. |
| Session | One signed-in device, one row in `auth_sessions`. |
| Signing key | The secret used to seal passes. Set with `DEVPATH_TOKENS_SIGNING_KEY` outside dev. |
| `membership_version` | A number in the pass for future role changes. Always 0 for now. |
| User-Agent | The browser's self-description in each request. Client-supplied, so never trusted. |

## 10. Limitations and what comes next

- **Passes cannot be cancelled early.** After a device is removed, its pass works for up to 10 minutes (ADR-0012).
- **No guessing protection yet.** Login is open to repeated attempts until the throttling PR (ADR-0015).
- **The 30-day card has no hard cap.** An active but stolen session stays alive until the user ends it from the devices screen (ADR-0018).
- **Unverified users get no hint.** They see the generic error and must find the original email. Signing up again resends the link; no dedicated resend (ADR-0024).
- **Sessions store no IP.** The column exists but is empty (ADR-0016).
- **Next:** the sessions list and revoke (refresh with a 10-second grace window and logout are done, see [refresh-and-logout-hld.md](refresh-and-logout-hld.md)); then password reset and throttling; then the devices screen; then the frontend work (ADR-0014).

## Open questions

1. **`Secure` cookie on plain `http://localhost`.** Chrome and Firefox accept `Secure` cookies on localhost; I did not check Safari. Unverified.
2. **Small timing difference.** For an existing account, a failed login also writes a log row, which an unknown address does not. Hashing dominates the time, so I expect the difference to be too small to matter, but I did not measure it.
3. **Very long passwords skip the hash.** A password over 128 characters is refused without hashing, so that case is faster. It reveals nothing about the account.
4. **Signing key rotation** has no procedure yet (ADR-0012). The `kid` makes it possible but nothing implements it.
5. **Render's client-IP header** is still unverified (ADR-0016).
