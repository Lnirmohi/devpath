# ADR-0013: Password hashing and breached-password check

- **Status:** Accepted
- **Date:** 2026-12-06

## Context

The spec requires Argon2id and a minimum length of 12 with a breached-password check. Parameters and runtime limits were open. The demo runs on a 512 MB instance.

## Decision

- Argon2id through Spring Security's `Argon2PasswordEncoder`. It needs BouncyCastle, a new dependency approved here.
- Explicit parameters: 19 MiB memory, 2 iterations, 1 parallelism (the OWASP minimum). The hash stores its parameters, so they can be raised and the hash rewritten on login. Spring's default is 16 MiB.
- At most 2 hashes run at once (semaphore), with a wait limit and then 503, because each hash holds about 19 MiB.
- Minimum length 12.
- Breached-password check through the HIBP range API: k-anonymity, padding header, 2-second timeout. If HIBP is unreachable, sign-up proceeds and a warning is logged.

## Options considered

| Option | For | Against |
| --- | --- | --- |
| Argon2id, 19 MiB (chosen) | OWASP first choice; memory-hard | Memory per hash; adds BouncyCastle |
| Spring default (16 MiB) | No tuning | Below the OWASP minimum |
| bcrypt | Built in | 72-byte input limit |
| Fail closed if HIBP is down | Strictest | Sign-up breaks when a third party is down |

## Consequences

- Hashing capacity is 2 at a time, with a wait of 2 seconds; a burst of logins past that gets 503 with Retry-After.
- Rehash on login needs a code path and a test.
- HIBP fail-open is a residual risk (see `docs/security.md`).
- Passwords may be at most 128 characters, which bounds hashing work.
