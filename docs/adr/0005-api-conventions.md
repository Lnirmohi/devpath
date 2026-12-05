# ADR-0005: Error format, API paths and TypeScript client

- **Status:** Accepted
- **Date:** 2026-12-05

## Context

The API contract and error shape must be fixed before the first endpoint.

## Decision

- Errors use RFC 9457 Problem Details, extended with `code`, `requestId` and, for validation failures, `errors[]`.
- Paths start with `/api/`, with no version segment.
- The TypeScript client uses `openapi-typescript` and `openapi-fetch`, with hand-written React Query hooks.
- The generated OpenAPI file is committed, and CI fails if it is stale.

## Options considered

| Option | For | Against |
| --- | --- | --- |
| Problem Details (chosen) / custom envelope | Standard; built into Spring | Extensions are ours to document |
| `/api/` (chosen) / `/api/v1/` | Matches the refresh cookie path in the spec | No version segment for breaking changes |
| openapi-typescript (chosen) / Orval / OpenAPI Generator | Small and typed | Hooks are written by hand |

## Consequences

StaleTab compatibility (previous version accepted for one release) relies on additive changes.
