# ADR-0020: Verify before "done" (Stop hook)

- **Status:** Accepted
- **Date:** 2026-12-12

## Context

The architect reviews every PR. To review fewer, the agent must not declare work done while the build is broken.

## Decision

- `scripts/verify.sh` runs the side that changed: backend `./gradlew check` (compile, tests, Spotless) and frontend `pnpm lint`, `tsc -b`, `format:check` and `pnpm test`. Both run if both changed. Docs-only changes run nothing.
- It is registered as a Claude Code `Stop` hook in the committed `.claude/settings.json`. Exit 2 blocks the stop and returns a short failure summary to the agent; exit 0 lets it stop.
- A side that already passed for exactly the same changes is skipped (`.claude/.verify-pass-*`, git-ignored).
- The same failure blocks at most 3 times in a row, then the stop is let through with a warning. An unfixable failure must not loop forever and burn tokens.
- If Docker is not running, the backend check fails with a message saying so.
- `.gitignore` now keeps `.claude/settings.json` and `.claude/agents/` and ignores the rest of `.claude/`. Before this, the hook config could not have been committed.

## Options considered

| Option | For | Against |
| --- | --- | --- |
| Stop hook running a script (chosen) | Enforced by the harness, not by the agent remembering | Slow when much changed; frontend alone is about 3 minutes |
| A rule in CLAUDE.md only | Free | Relies on the agent; not enforced |
| Pre-push git hook | Also covers manual work | Does not stop the agent from saying "done"; easy to bypass with `--no-verify` |
| Always run both sides | Simpler | Slow; the architect asked for changed sides only |

## Consequences

- Each end-of-turn after a code change can cost minutes the first time; the pass cache removes repeats.
- The 3-block limit means a stubborn failure can be let through. The script says so, and the agent must report it as not verified.
- `check` does not run dependency-check, Playwright E2E or the Docker image build; CI still does.
- The hook is local to this machine's Claude Code. CI remains the real gate.
