# DevPath Threat Model (Identity slice)

Referenced by the OWASP table in `docs/spec.md`. Each control names the ADR that defines it. Update this file when a slice changes the attack surface.

## Scope

- Slice 1 identity: sign-up, email verification, login, refresh, logout, password reset, device sessions, and the outbox that sends email.
- Current deployment: one Render service (API, worker and frontend together, ADR-0003, ADR-0009), Neon Postgres, Upstash Redis, an SMTP provider (ADR-0010).
- Out of scope for now: workspaces, GitHub, AI features. They get their own sections in later slices.

## Assets

| Asset | Why it matters |
| --- | --- |
| Passwords and hashes | Reused elsewhere by users |
| Refresh tokens and sessions | Give long-lived access |
| Access tokens | Give access for up to 10 minutes |
| Verification and reset links | Give account takeover if stolen |
| Email addresses and IPs | Personal data |
| Signing secret (`JWT` secret) | Forges any access token |

## Actors

| Actor | Capability |
| --- | --- |
| Anonymous attacker | Calls public endpoints, guesses passwords, probes for registered emails |
| Authenticated user | Calls any endpoint with a valid token; may try other users' sessions |
| Malicious tab or site | Runs in the victim's browser; can send cross-site requests |
| Compromised email inbox | Reads verification and reset links |
| Curious operator | Reads the database, logs or outbox rows |

## Trust boundaries

1. Browser to Render proxy to API: all input is untrusted; the client IP comes from the proxy-appended header only (ADR-0016).
2. API to Postgres and Redis: trusted network, but stored data is assumed readable by an operator, so secrets are stored hashed.
3. API to SMTP provider and HIBP: third parties; failure must not open or break auth.
4. Email inbox: outside our control after delivery.

## Threats and controls

| Area | Threat | Control | ADR |
| --- | --- | --- | --- |
| Sign-up | Learn which emails are registered | Always 202; existing emails get a different email; password hashed either way | 0014 |
| Sign-up | Weak or breached password | Minimum 12; HIBP range check | 0013 |
| Sign-up | Hash flood exhausts memory | At most 2 concurrent hashes, then 503 | 0013 |
| Sign-up | Email flood to a victim | Reset and unlock emails limited to 1 per hour per account; sign-up limits in PR 3 | 0015, 0014 |
| Verification | Stolen or guessed link | Random token, only its hash stored, 30-minute expiry, single use | 0010, 0011 |
| Verification | Email scanner consumes link | Link opens a frontend page that POSTs the token | 0014 |
| Login | Password guessing | Per (account, IP) doubling delay, 429 with `Retry-After`; 20 per minute per IP | 0015 |
| Login | Lock a victim out | No short lockout; hard lock only at 50 failures in 24 hours, cleared by reset | 0015 |
| Login | Learn which emails exist | Same response and timing for unknown emails | 0015 |
| Login | Unverified account signs in | Verified email required | 0014 |
| Login | Cross-site login request | Custom header and matching `Origin`; `SameSite=Strict` | 0012 |
| Refresh | Stolen refresh cookie | HttpOnly, Secure, `__Secure-` prefix, rotation on every use, 30-day idle limit (renewed on use) | 0012 |
| Refresh | Replay of a used token | Outside the 10-second grace window the family and session are revoked | 0012 |
| Refresh | Cross-site refresh request | Custom header, `Origin` check, `SameSite=Strict` | 0012 |
| Access token | Token theft from storage | Kept in memory only; 10-minute life | 0012 |
| Access token | Forged token | HS256 secret from environment; `kid` allows rotation | 0012 |
| Logout | Session survives logout | Server-side revocation; refresh token dies at once | 0012 |
| Password reset | Takeover through a stolen link | 30-minute single-use token, hash only; 1 email per hour per account | 0010, 0015 |
| Password reset | Learn which emails exist | Same response for unknown emails | 0014, 0015 |
| Sessions list | Revoke or read another user's session | `DELETE sessions/{id}` checks ownership; tested | 0014 |
| Sessions list | Misleading device labels | Labels are cosmetic and never used for decisions | 0016 |
| Outbox and email | Live secret leaks from the outbox | Rows hold ids and a type only; worker creates the token | 0010 |
| Outbox and email | Duplicate or lost email | Claim with `SKIP LOCKED`; backoff retries; dead-letter after max attempts; retry invalidates the earlier token | 0010 |
| Security events | Event log exposes personal data | IPs kept 90 days, then deleted | 0011 |

## Residual risks

- **Login has no throttling yet.** Login is live, but rate limits and doubling delays arrive in the next backend PR (ADR-0015). Until then guessing is limited only by the 2-hash concurrency cap.
- **Access-token window.** After a device is killed or a logout, the access token works for up to 10 minutes. Slice 2 LiveRoles adds instant revocation (ADR-0012).
- **Free-tier sleep.** The service sleeps when idle, so email and background work wait until it wakes (ADR-0009, ADR-0010).
- **Email deliverability.** No owned domain yet; SPF, DKIM and DMARC are not in place, so verification email may land in spam (ADR-0010).
- **HIBP fail-open.** If the range API is down, sign-up proceeds with a logged warning (ADR-0013).
- **Render client-IP header unverified.** IP limits are not reliable until the real header is checked on the live demo (ADR-0016).
- **No CAPTCHA.** A distributed attacker across many IPs is slowed less by per-IP throttling (ADR-0015).
- **Redis fallback.** If Redis is down, the in-process limiter is per instance and resets on restart (ADR-0015).
