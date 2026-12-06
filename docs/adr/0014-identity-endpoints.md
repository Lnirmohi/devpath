# ADR-0014: Identity endpoints and delivery order

- **Status:** Accepted
- **Date:** 2026-12-06

## Context

Slice 1 needs a fixed endpoint list and a safe sign-up flow before code starts.

## Decision

Endpoints live under `/api/auth/`, with no version segment (ADR-0005):

| Method | Path |
| --- | --- |
| POST | `register`, `verify-email`, `login`, `refresh`, `logout`, `password-reset/request`, `password-reset/confirm` |
| GET | `me`, `sessions` |
| DELETE | `sessions/{id}` (must check the session belongs to the caller; tested) |

- Registration always answers 202 "check your email", whether or not the email exists. For an existing email the worker sends an "you already have an account" email instead of a verification link. The password is hashed in both cases, so timing does not reveal existence.
- A verified email is required to log in.
- Verification and reset links open a frontend page that POSTs the token.
- Exact request and response shapes live in `docs/api/openapi.json`, not here.

**Delivery order (PRs)**

1. Users, sign-up, email verification
2. Login, refresh, logout, sessions
3. Password reset, rate limits, throttling
4. Active-devices screen
5. TabSafe and BackButton in the frontend

## Options considered

| Option | For | Against |
| --- | --- | --- |
| Always 202 (chosen) / 409 for an existing email | Does not reveal which emails exist | A user who mistypes gets no instant feedback |
| Link opens frontend page that POSTs (chosen) / GET endpoint verifies | Email scanners that follow links cannot consume the token | One more frontend page |

## Consequences

- Hashing on the existing-email path costs the same CPU as a real sign-up (see the concurrency limit in ADR-0013).
- Cleanup of unverified accounts is not specified.
- Until PR 3, rate limits are not in place.
