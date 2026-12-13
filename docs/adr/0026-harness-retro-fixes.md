# ADR-0026: Harness retro fixes (stray bytes, reviewer freshness, polling)

- **Status:** Accepted
- **Date:** 2026-12-13

## Context

A retrospective of the harness-building session found three repeat costs:

1. Scripts written through an inline `python -` or `cat >` heredoc four times ended up with raw control bytes. Each was caught late by a manual scan.
2. `CLAUDE.md` says to re-run the reviewer until it returns no BLOCKERs, but nothing checked it. The reviewer ran once and later fixes went unreviewed.
3. Polling (wake-ups, sleep loops, repeated `gh` calls) spent many tokens before `watch-pr.sh` existed.

## Decision

- **Stray bytes:** one shared scan (`scripts/lib/stray-bytes.sh`) runs from `scripts/verify.sh` (always, before any side check), from a new `.githooks/pre-commit` (on staged files, once `core.hooksPath` is set) and from `scripts/test-harness.sh`. `CLAUDE.md` tells agents to write scripts with the Write tool.
- **Reviewer freshness:** `scripts/pr-preflight.sh --reviewed` records a hash of `git diff origin/main...HEAD` in `.claude/.reviewed-diff`. A plain `scripts/pr-preflight.sh` exits 1 and says NEVER RUN or STALE until the recorded hash matches the current diff. It is a tripwire for the agent, not a security control: the file is local.
- **Polling:** the harness test fails if any script except `watch-pr.sh` sleeps or uses `--watch`. `scripts/README.md` lists the scripts; `CLAUDE.md` points to it instead of restating each one.

## Options considered

| Option | For | Against |
| --- | --- | --- |
| Scan only in the harness test | No new files | Catches the byte after commit, in CI |
| Scan in `verify.sh` plus pre-commit (chosen) | Catches it when written and when staged | Pre-commit is opt-in per machine |
| Enforce reviewer freshness in CI | Not bypassable locally | The reviewer is a local subagent; CI cannot see its runs |
| Local hash check in preflight (chosen) | Cheap, fails at the right moment | Local only |

## Consequences

Stray bytes fail fast. A PR cannot be preflighted clean after an unreviewed change. The sleep check will need an allowlist edit if a second polling script is ever justified. Changes to `scripts/**`, `.githooks/**` and `CLAUDE.md` are gated, so this PR needs the architect.
