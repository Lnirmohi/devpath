# ADR-0021: Reviewer subagent before every PR

- **Status:** Accepted
- **Date:** 2026-12-12

## Context

The architect wants an independent review to catch what the author missed before a PR reaches them.

## Decision

- `.claude/agents/reviewer.md` defines a skeptical, read-only reviewer. Its tools are `Read`, `Grep` and `Glob` only, so it cannot edit anything or run commands.
- It works from a saved diff passed by the author and checks the spec's Definition of Done, the Engineering depth table, the OWASP table, the CLAUDE.md rules, and test quality.
- It returns BLOCKER, SHOULD-FIX and NIT findings with file and line. A finding must point at something real; it must say when unsure.
- CLAUDE.md requires running it before any PR, fixing all BLOCKERs and SHOULD-FIXes, re-running until no BLOCKERs, and pasting its final report into the PR description.

## Options considered

| Option | For | Against |
| --- | --- | --- |
| Read-only subagent (chosen) | Cannot "fix" its own findings or change the diff; independent context | Cannot run tests or `git`; needs the diff handed over |
| Subagent with Bash | Could run `git diff` and tests | Could edit or write files; no longer read-only |
| Same agent reviews its own work | No extra step | Not independent |

## Consequences

- The reviewer and the author are the same model, so shared blind spots remain. This is why AI review in CI and human review of gated PRs stay.
- It adds one step and some tokens per PR.
- A new agent file may need a Claude Code restart or `/agents` reload before it is available.
