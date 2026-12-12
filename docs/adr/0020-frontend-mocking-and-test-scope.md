# ADR-0020: Frontend mocking and test scope

- **Status:** Accepted
- **Date:** 2026-12-12

## Context

The frontend is built while the backend is still adding endpoints. The frontend needs a way to work against endpoints that are not merged yet, and a rule for how much to test before the app is complete.

## Decision

**Mocking**

- Use MSW (`msw`, dev dependency) for Vitest and for browser dev mode. Handlers are typed from the generated `schema.d.ts`; types are never written by hand.
- A mock exists only for an endpoint that is in `docs/api/openapi.json`. If the contract lacks an endpoint, the work waits for the backend PR. No hand-written contract types.
- Playwright E2E runs against the real backend for merged endpoints. It uses mocks only for endpoints not yet merged, and each such test is removed or switched to the real endpoint once the backend lands.

**Test scope until the app is complete**

- Test what is crucial: auth and session flows, the Engineering depth failure modes, form validation and error mapping, and each user path's E2E test.
- Non-crucial tests (purely presentational components, visual variants, rarely used edge cases) are not written now. Each one is logged in `docs/backlog.md` under "Engineering backlog" and picked up after app development.
- This rule applies across the app, not only to the frontend.
- It does not relax the Definition of done items for keyboard and screen-reader checks, lint, types, or the failure-mode tests.

## Options considered

| Option | For | Against |
| --- | --- | --- |
| MSW (chosen) | One mock layer for unit tests and dev mode; typed from the contract | New dev dependency |
| Playwright `page.route` and fetch stubs only | No dependency | No dev-mode mocking; duplicated stubs |
| Mock server script in `scripts/` | Works for any client | Shared file; more to maintain |
| Full test coverage now (not chosen) | Fewer gaps later | Slows delivery of the main paths |

## Consequences

- Mocks follow the contract, so a contract change shows up as a type error in the handlers.
- The backlog grows until app development ends. It must be reviewed then, and nothing in it may touch a failure-mode test.
