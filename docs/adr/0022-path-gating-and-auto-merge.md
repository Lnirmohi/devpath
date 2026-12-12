# ADR-0022: Path-based gating and auto-merge

- **Status:** Accepted
- **Date:** 2026-12-12

## Context

The architect wants to review only the PRs that carry architectural or security risk, and let the rest merge once checks pass.

## Decision

- CI (`ci.yml`) already runs the full suite on every PR. It gains a `harness` job (runs `scripts/test-harness.sh`) and a job `all-checks` that succeeds only if backend, frontend, dependency-check, image and harness all succeed. `all-checks` is the one stable name to require.
- `.github/workflows/gate.yml` labels a PR `needs-architect` when it changes any of:
  - database migrations;
  - Spring Security and identity code, main and test (`platform/security`, `identity`);
  - Spring configuration (`application*.yml`, `.yaml`, `.properties`) and `backend/src/test/resources/`;
  - the OpenAPI spec, every ADR (`docs/adr/**`) and `docs/spec.md`, because they record the architect's decisions;
  - dependency and build files (`build.gradle.kts`, `settings.gradle.kts`, `backend/gradle/`, `backend/gradlew`, `backend/gradle.properties`, `frontend/package.json`, `frontend/pnpm-lock.yaml`) and any `Dockerfile`;
  - `frontend/src/auth/**`;
  - the harness and what runs on developer machines: `CLAUDE.md`, `.claude/**`, `.github/**`, `.githooks/**`, `scripts/**`;
  - any PR that deletes a test file, or moves one away (`src/test/`, `e2e/`, `__tests__/`, `test/` or `tests/` directories, `*.test.*`, `*.spec.*`);
- "Waits for the architect" means auto-merge is switched off for that PR, so only a person merges it. It is not an approval requirement; with one writer on the repository that is enough.
- Any other PR gets `gh pr merge --auto --squash`, which merges when the required checks pass. Drafts are skipped.
- The gate fails closed. On a gated PR it switches auto-merge off and then reads the PR to confirm it is off, before labeling; if it is still on, the job fails. Any other error switches auto-merge off again before the job fails. On an eligible PR nothing is switched off first; a new push resets the PR's checks and the gate finishes in seconds, so there is no window. Making the `gate` check required adds a second layer.
- A PR with 3000 or more changed files is gated, because the files API lists at most 3000.
- Path matching ignores letter case, because the developer machine is Windows, where `.Claude/` and `.claude/` are the same directory. A broken path pattern (grep exit status 2) makes the gate switch auto-merge off and fail; it is never read as "not gated".
- Known limits, found in a security review on 2026-12-12 and left for the architect to decide: paths that can execute code but are not in the list (`.mcp.json`, `frontend/.npmrc`, `frontend/.pnpmfile.cjs`, `pnpm-workspace.yaml`, `compose.yaml`, `buildSrc/`, nested `*.gradle.kts`); CI runs a PR's own copy of the harness, so green CI on a PR that edits the harness proves nothing about the gate; GitHub Actions are pinned to major tags, not commit SHAs.
- `scripts/test-harness.sh` runs the gate's real script against a fake `gh` (gated, ungated, still-armed, API failure, non-owner, fork, huge, draft, test deletion and rename, and `hold` cases), with the same shell flags as production.
- The workflow needs `contents: write` and `pull-requests: write` because `gh pr merge --auto` needs both. It never checks out PR code.
- A PR labeled `hold` never gets auto-merge from the gate. The gate switches auto-merge off and confirms it. On a PR the gate would otherwise let merge it then leaves every label alone, so the architect can hold any such PR; a PR that touches gated paths is still labeled `needs-architect`. The label is matched in any letter case and must be created once by the architect (README). Without `hold`, the gate removes `needs-architect` from a non-gated PR on its next run.
- A PR not authored by the repository owner, or from a fork, is treated as gated, because this repository is public.
- The workflow uses `pull_request_target` and never checks out PR code. It runs from `main`, so a PR cannot edit it to skip its own gate. It reads only the changed-file list through the API.
- Repository settings (branch protection, required checks, allow auto-merge) are changed by the architect, not by the agent.

## Options considered

| Option | For | Against |
| --- | --- | --- |
| `pull_request_target` reading the file list (chosen) | A PR cannot weaken its own gate | Needs care never to check out PR code |
| `pull_request` workflow | Simpler | The PR's own copy of the workflow runs, so it could remove its own label |
| `actions/labeler` | Declarative | A new third-party action to approve |
| Label by hand | No workflow | Easy to forget |

## Consequences

- Docs other than `docs/adr/**` and `docs/spec.md` (README, `docs/design/**`, `docs/security.md`) are not gated and can auto-merge.
- The setup uses "require branches to be up to date" (`strict=true`). A merge made with the Actions token may not start the `push` workflow on `main`, and this setting is what makes that acceptable: the PR's checks ran on exactly what lands. The cost is that an auto-merging PR waits for a branch update when another PR merges first.
- Every run of the gate ended in `startup_failure` after it was merged and made required, so the required `gate` check never reported and every PR was blocked (found 2026-12-12). GitHub's message says it restricts `pull_request_target` on public repositories by default and that an Actions policy is needed to allow it. That is the believed cause; it is confirmed only when the first gate run succeeds after the policy is set. GitHub's page says the default policy was in "evaluate" mode with enforcement planned for 2026-12-02, which fits the timing but is unverified. The gate never checks out or runs PR code, which is what GitHub's guidance for this trigger asks. If the policy cannot be used, the fallback is the `pull_request` trigger, where a PR runs its own copy of the workflow and could change its own gate; that is weaker and needs a new ADR.
- Auto-merge needs the repository setting and a required check, or GitHub refuses it. Merges made by the Actions token may not start the `push` workflow on `main`; check after the first auto-merge.
- The gate creates the `needs-architect` label itself if it is missing. The repository settings in the README ("One-time repository setup") must be done by the architect.
- Removing the `needs-architect` label by hand is undone by the next run of the gate, and so is adding it by hand to a non-gated PR (the gate removes it). To hold a PR, use the `hold` label.
- The `gh pr merge --auto` permissions were set from GitHub's documented example and have not been proven on a real PR. Check the first run.
