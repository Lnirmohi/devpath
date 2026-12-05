# ADR-0001: Local development, integration test and demo data setup

- **Status:** Accepted
- **Date:** 2026-12-05

## Context

DevPath needs Postgres 16 and Redis 7 for local development, for integration tests and for the demo. The development machine is native Windows with Git Bash. WSL Ubuntu is not installed, and disk space does not favour adding it.

## Decision

| Environment | Postgres | Redis |
| --- | --- | --- |
| Local development | Docker Compose | Docker Compose |
| Integration tests (local and CI) | Testcontainers | Testcontainers |
| Demo | Neon | Upstash |

- All scripts and documented commands must work in Git Bash. Nothing may assume WSL or Linux paths.
- Local and test containers use the same major versions: Postgres 16 and Redis 7. The Neon project is created on Postgres 16.
- Integration tests start their own containers and do not depend on the Compose stack.
- Flyway migrations are the only way the schema is created or changed, in all three environments.
- Connection settings come from environment variables. Neon and Upstash credentials are never committed, and both connections use TLS.

This ADR does not choose the application host (Render or Railway).

## Options considered

Only the chosen setup was specified. The alternatives below are recorded for context.

| Option | For | Against |
| --- | --- | --- |
| Docker Compose and Testcontainers (chosen) | Matches the spec; reproducible; tests run against real Postgres and Redis | Docker Desktop must be running; images and volumes use disk space |
| Postgres and Redis installed on Windows | No container runtime for development | Redis has no official native Windows build; versions drift from CI |
| Develop directly against Neon and Upstash | Nothing to run locally | Needs a network; shared state; consumes hosted quotas |
| In-memory substitutes in tests (such as H2) | Fast; no Docker | Behaves differently from Postgres (triggers, locking); cannot stand in for Redis Streams |

## Consequences

- Docker Desktop is a prerequisite for development and for integration tests. It runs Linux containers in its own WSL 2 distribution (`docker-desktop`), so no Ubuntu distribution is needed.
- The Testcontainers version must work with the installed Docker Engine (29.x). This means the 2.x line or 1.21.4 and later; confirm with the first integration test.
- Local Redis and Upstash are not identical. Streams consumer groups and pub/sub must be verified against Upstash before the first demo.
- Background polling (outbox publisher, stream consumers) may consume Upstash command quota and keep Neon compute awake. Check both against current plan limits before the first demo, and keep polling intervals configurable.
