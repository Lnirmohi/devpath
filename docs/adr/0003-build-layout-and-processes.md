# ADR-0003: Build tool, repository layout and process model

- **Status:** Accepted
- **Date:** 2026-12-05

## Context

Slice 0 needs a repository layout and a way to run the API and worker processes from one codebase.

## Decision

- Gradle with the Kotlin DSL, using the wrapper.
- One repository with `backend/` and `frontend/`. JavaScript packages are managed with pnpm.
- One Spring Boot application with `api` and `worker` profiles. Both profiles can run in one process.
- Only the `platform` module package is created now. Other module packages are named and added when their slice starts.

## Options considered

| Option | For | Against |
| --- | --- | --- |
| Gradle (chosen) / Maven | Spec default; concise | Maven is simpler to read |
| pnpm (chosen) / npm / Nx or Turborepo | Already installed; saves disk space | Monorepo tools add little for one frontend |
| One app with profiles (chosen) / two Gradle apps | Less build structure; cheap demo | Process separation is by convention |

## Consequences

Code that must run in only one process has to be bound to its profile, and tested that way.
