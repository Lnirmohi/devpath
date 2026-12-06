# ADR-0019: Local build and test speed

- **Status:** Accepted
- **Date:** 2026-12-06

## Context

The dev machine has 8 GB of RAM, shared with Docker. The full backend build took about 2 minutes, and a Gradle JVM has run out of native memory once. Measured per-class times showed that test startup (containers and Spring contexts) dominates. Argon2 hashing does not: 18 login tests took 4.3 s.

## Decision

- Testcontainers reuse for Postgres and Redis (`withReuse(true)`). It only takes effect where a developer opts in with `testcontainers.reuse.enable=true` in their own `~/.testcontainers.properties`, so CI always starts fresh containers.
- `backend/gradle.properties` enables the build cache and configuration cache and caps the daemon at 1 GB with the serial garbage collector.
- While iterating, run the affected test class; run the full build once before pushing. CI is the place for the rest of the checks.
- Password hashing parameters stay as in ADR-0013 in every environment. No test-only weaker settings.

## Options considered

| Option | For | Against |
| --- | --- | --- |
| Reuse containers (chosen) | Full test run about 110 s down to about 63 s | Data persists between runs; needs the hook or a manual reset after migration changes |
| Cheaper Argon2 in tests | Less CPU and memory | Saves little (measured); touches security code |
| Share one Postgres from Compose | No container start at all | Tests would depend on a hand-started service |
| Bigger Gradle heap | Fewer slowdowns on large builds | Raises the risk of running out of memory next to Docker |

## Consequences

- Git hooks in `.githooks/` (enabled with `git config core.hooksPath .githooks`) remove the reused containers after a checkout or pull that changes migrations. They find containers by Testcontainers' label, because Compose uses the same image names. A rebase does not trigger them; `scripts/reset-test-containers.sh` does it by hand.
- The configuration cache can break if a plugin stops supporting it. Remove the line in `gradle.properties` if that happens.
- The remaining cost is Spring context startup. Tests that use different settings or profiles each pay for a separate context.
