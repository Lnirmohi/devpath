# ADR-0022: Path-based gating and auto-merge

- **Status:** Accepted
- **Date:** 2026-12-12

## Context

The architect wants to review only the PRs that carry architectural or security risk, and let the rest merge once checks pass.

## Decision

- CI (`ci.yml`) already runs the full suite on every PR. It gains one job, `all-checks`, that succeeds only if backend, frontend, dependency-check and image all succeed. This is the one stable name to require.
- `.github/workflows/gate.yml` labels a PR `needs-architect` when it changes any of:
  - database migrations;
  - Spring Security and identity code, main and test (`platform/security`, `identity`);
  - Spring configuration (`application*.yml`);
  - the OpenAPI spec;
  - dependency files (`build.gradle.kts`, `settings.gradle.kts`, `backend/gradle/`, `frontend/package.json`, `frontend/pnpm-lock.yaml`);
  - the harness: `CLAUDE.md`, `.claude/**`, `.github/**`, `scripts/verify.sh`.
- A PR with the label waits for the architect. Any other PR gets `gh pr merge --auto --squash`, which merges when the required checks pass. Drafts are skipped.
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

- Test files under `identity` and `platform/security` are gated, so weakening a security test needs approval. ADR and docs paths are not gated; a docs PR that records a security decision can auto-merge. Say if `docs/adr/**` and `docs/security.md` should be added.
- Auto-merge needs the repository setting and a required check, or GitHub refuses it. Merges made by the Actions token may not start the `push` workflow on `main`; check after the first auto-merge.
- A one-time label creation and the settings in the README must be done by the architect.
- Removing the `needs-architect` label by hand is undone by the next run of the gate.
