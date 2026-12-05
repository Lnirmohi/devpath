# ADR-0006: Database conventions and baseline

- **Status:** Accepted
- **Date:** 2026-12-05

## Context

Naming and identifier conventions are hard to change once tables exist.

## Decision

- Primary keys are UUIDv7.
- Table names are plural; timestamps use `timestamptz`.
- Slice 0 creates no tables. Each table is designed with its first feature.

## Options considered

| Option | For | Against |
| --- | --- | --- |
| UUIDv7 (chosen) / `bigint` identity | Not guessable by sequence; roughly time ordered | Larger; Postgres 16 has no built-in generator, so the application creates them |
| No tables now (chosen) / outbox and activity tables | No speculative schema | The first feature migration carries more |

## Consequences

Authorization must never rely on identifiers being hard to guess. UUIDv7 also reveals creation time.
