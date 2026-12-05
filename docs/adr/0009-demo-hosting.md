# ADR-0009: Demo application hosting

- **Status:** Accepted
- **Date:** 2026-12-05

## Context

The demo needs a host for the application. Data hosting is covered by ADR-0001.

## Decision

- Render hosts the demo.
- The frontend and API are served from the same site, so the `SameSite=Strict` refresh cookie is sent.

## Options considered

| Option | For | Against |
| --- | --- | --- |
| Render (chosen) | Free web services | They sleep when idle |
| Railway | Does not rely on a sleeping free service | Limited after its trial |
| Defer to Slice 1 | Less work now | Slice 0 would have no demo |

## Consequences

- On a free plan, the `api` and `worker` profiles run in one process (ADR-0003), and background work stops while the service sleeps.
- Spring Boot serves the built frontend, as one Docker web service. Frontend files are public; any other path outside the health checks stays denied.
- Splitting into a separate static site later means changing deployment configuration and keeping `/api` on the same site.
- Plan limits come from third-party summaries; confirm them on Render's pricing page.
