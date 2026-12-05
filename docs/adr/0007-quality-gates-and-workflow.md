# ADR-0007: Lint, format, repository workflow and CI gates

- **Status:** Accepted
- **Date:** 2026-12-05

## Context

Every change needs the same automated checks from the start.

## Decision

- Java: Spotless. Web: ESLint (including accessibility rules) and Prettier.
- GitHub, with short-lived branches and squash merge.
- CI requires build, tests and lint to pass, and fails on high-severity vulnerabilities.

## Options considered

| Option | For | Against |
| --- | --- | --- |
| Spotless (chosen) / Checkstyle | Fixes formatting automatically | Not a style-rule checker |
| ESLint and Prettier (chosen) / Biome | Mature accessibility rules | Two tools |
| Short branches (chosen) / long-lived `develop` | Simple history | Needs reliable CI |

## Consequences

The repository is public. Nothing secret or personal may be committed.
