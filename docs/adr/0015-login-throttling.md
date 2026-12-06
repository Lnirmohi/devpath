# ADR-0015: Login throttling instead of lockout

- **Status:** Accepted
- **Date:** 2026-12-06

## Context

The spec says lockout with email unlock. An attacker could lock any victim out by typing their email 5 times, and unlock emails become an inbox-flooding tool. NIST 800-63B prefers throttling.

## Decision

- Failures are counted per (account, IP) pair. Each failure raises a delay that doubles from 1 s to a 15-minute cap, enforced as 429 with `Retry-After`. No threads sleep.
- 20 login attempts per minute per IP across accounts.
- A hard lock (`users.locked_until`) applies only at a very high count (50 failures in 24 hours). It requires a password reset, not an unlock link.
- Reset and unlock emails are limited to 1 per hour per account.
- Unknown emails get the same response and timing (spec QuietLogin).
- CAPTCHA step-up is left for later.
- Counters live in Redis: about 2-3 commands per attempt, on login and reset endpoints only, roughly 170,000 attempts a month on the free plan. When Redis is unavailable, a simple in-process limiter takes over, so login neither opens up nor breaks.

This changes the spec's QuietLogin row.

## Options considered

| Option | For | Against |
| --- | --- | --- |
| Per (account, IP) throttle (chosen) | A victim is not locked out by an attacker's guesses | A distributed attack across many IPs is slowed less |
| Hard lockout after 5 failures (spec) | Simple | Denial of service on any account; email flooding |
| CAPTCHA now | Stops bots | Third-party dependency; deferred |

## Consequences

- The in-process fallback is per instance and resets on restart.
- The hard lock at 50 failures can still be triggered by a distributed attacker; the victim recovers through reset.
- Redis cost scales with login attempts; watch the monthly command count.
- Limits beyond those above are not specified.
