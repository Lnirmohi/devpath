# ADR-0027: CI trust and gate coverage

- **Status:** Accepted
- **Date:** 2026-12-13

## Context

ADR-0022 left four known limits from the security review of 2026-12-12: paths that can run code but are not gated, local hooks that run a checked-out branch's code, GitHub Actions pinned to tags, and CI running a PR's own copy of the harness. The architect chose the recommended option for each.

## Decision

- **Gate more paths.** `needs-architect` also covers `.mcp.json`, `.npmrc`, `.pnpmfile.cjs`, `pnpm-workspace.yaml`, `compose*.yaml` and `docker-compose*.yml`, `buildSrc/`, and every `*.gradle.kts`, at any depth.
- **Local hooks stay opt-in.** `core.hooksPath` is set by hand, never by a script. Untrusted PRs are reviewed with `gh pr diff N`, never checked out (README, "Trust boundary").
- **Pin actions to commit SHAs.** Every `uses:` in `.github/workflows/` is a 40-character SHA followed by a `# vN` comment. Dependabot's `github-actions` entry already updates SHA pins and keeps the comment. The harness fails on an unpinned action.
- **A floor for the harness.** On pull requests the `harness` job runs the PR's own `scripts/test-harness.sh` and then the base branch's copy against the PR's tree. A PR that weakens a script, the gate or `verify.sh` must still pass the tests `main` already has.

## Options considered

| Option | For | Against |
| --- | --- | --- |
| Run only the base harness | Cannot be weakened by the PR | New tests in the PR never run |
| Run both (chosen) | New tests run and the floor holds | A PR that deliberately changes tested behaviour fails the floor and needs the architect |
| Pin to SHAs, no Dependabot | Simple | Pins go stale |
| Pin to SHAs, Dependabot updates them (chosen) | Pins stay current | One more weekly PR per action update |

## Consequences

- The floor does not protect against a PR that edits `ci.yml` to remove the floor step, and the harness check for the step is a tripwire (it reads the harness job's lines, not the workflow's behaviour). `.github/**` is gated, so the architect sees that edit; the `gate` workflow runs from `main` and cannot be skipped by a PR.
- When a PR changes behaviour that `main`'s harness tests, the floor step fails. The architect decides, and the next PR runs against the updated copy.
- New pinned actions must come with a version comment, or the harness fails.
- ADR-0022's "known limits" bullet is resolved by this ADR.
