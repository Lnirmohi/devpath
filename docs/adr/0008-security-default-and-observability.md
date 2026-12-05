# ADR-0008: Default security posture and Slice 0 observability

- **Status:** Accepted
- **Date:** 2026-12-05

## Context

Endpoints will be added before authentication exists in Slice 1.

## Decision

- Spring Security denies every request except health checks, plus API docs in the dev profile.
- Slice 0 adds JSON logs with request IDs. Metrics and tracing come later.

## Options considered

| Option | For | Against |
| --- | --- | --- |
| Deny by default (chosen) / open until Slice 1 | Nothing is exposed by accident | Each public path must be listed |
| Logs and request IDs (chosen) / full observability now | Enough for the error format | No metrics or traces yet |

## Consequences

A new endpoint is unreachable until its access rule is written and tested.
