# ADR-0017: Pull request scope

- **Status:** Accepted
- **Date:** 2026-12-06

## Context

PR #6 changed 68 files (about 3,000 lines) across ADRs, mail, outbox, identity and generated types. A change that large cannot be reviewed closely, so the reviewer cannot catch problems or learn from it.

## Decision

One concern per PR. The kinds are:

1. **Docs/ADR**: decisions, threat models, process notes. Merged before the code that depends on them.
2. **Backend**: one step of a feature.
3. **Frontend**: one user-facing path, with its Playwright E2E test.
4. **Process**: CI, tooling, repository settings.

What travels with its PR:

- The OpenAPI file and the regenerated TypeScript types (`schema.d.ts`) go with the backend PR that changes the contract. They are derived output, and CI fails if they drift. No other frontend file goes in a backend PR.
- Docs that describe the change (README, an ADR for a decision made in that PR) go with the code.

Size: aim for about 400 changed lines, excluding generated files and tests. A larger PR needs a reason in its description, or should be split.

The Definition of done in the spec applies per PR, with one change: the E2E test belongs to the frontend PR that delivers the user path. A backend PR is covered by its integration tests.

## Options considered

| Option | For | Against |
| --- | --- | --- |
| One concern per PR (chosen) | Reviewable, easy to revert | More PRs; frontend lags backend |
| Vertical slice (backend and frontend together) | A working path per PR | Large diffs, two kinds of review |
| Strict frontend/backend split with no exceptions | Simple rule | Generated types would break CI or sit in a separate PR |

## Consequences

- More PRs, each small enough to review fully.
- A backend endpoint can merge before any UI uses it.
- The frontend PR for a path is where its E2E test and accessibility check happen.
- The 400-line figure is a guideline, not a CI gate.
