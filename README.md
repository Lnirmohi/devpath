# DevPath

A project management workspace where a developer takes a side project from idea to release. See the [product spec](docs/spec.md) and the [decision records](docs/adr/).

Status: Slice 1 (identity) is in progress; Slice 0 (foundations) is done.

## Prerequisites

Docker Desktop (running), JDK 25, Node 24 and pnpm 12. Commands are for Git Bash.

## Run locally

```bash
docker compose up -d --wait            # Postgres 16, Redis 7 and Mailpit
cd backend && ./gradlew bootRun        # API on http://localhost:8080 (profiles api, worker, dev)
```

In a second terminal:

```bash
cd frontend && pnpm install && pnpm dev   # http://localhost:5173
```

If port 5432 or 6379 is taken, set `POSTGRES_PORT` or `REDIS_PORT` before both Compose and `bootRun`.

## Email

Compose also starts [Mailpit](https://mailpit.axllent.org), which catches every email the app sends locally. Open the inbox at http://localhost:8025 (SMTP on port 1025). Override with `MAILPIT_UI_PORT` and `MAILPIT_SMTP_PORT`. Outside the dev profile, set the `SPRING_MAIL_*`, `DEVPATH_MAIL_FROM` and `DEVPATH_PUBLIC_BASE_URL` variables from [`.env.example`](.env.example).

## Signing in

`POST /api/auth/login` returns a 10-minute access token in the body and sets the refresh token as an `HttpOnly` cookie (`__Secure-refresh`, path `/api/auth`). `POST /api/auth/refresh` swaps the cookie for a new access token and rotates the cookie; a second request with the same cookie within 10 seconds gets an access token only. `POST /api/auth/logout` ends the session and always returns 204. Login, refresh and logout also need the header `X-DevPath-CSRF: 1` and an `Origin` that matches `DEVPATH_SECURITY_ALLOWED_ORIGINS` (or `DEVPATH_PUBLIC_BASE_URL`). Send the access token as `Authorization: Bearer ...` to endpoints such as `GET /api/auth/me`. Outside the dev profile, set `DEVPATH_TOKENS_SIGNING_KEY` (see [`.env.example`](.env.example)). In dev a random key is made at startup, so tokens stop working after a restart.

## Check your work

```bash
cd backend && ./gradlew spotlessApply build
cd frontend && pnpm format && pnpm lint && pnpm test && pnpm e2e
```

Run `pnpm exec playwright install chromium` once before the first `pnpm e2e`.

**While iterating**, run one test class (`./gradlew test --tests dev.devpath.identity.LoginIT`) and the full `build` once before pushing.

**Faster integration tests (optional, per machine).** Add `testcontainers.reuse.enable=true` to `~/.testcontainers.properties`. Postgres and Redis then stay running between test runs, which roughly halves the full backend test time. CI is not affected. Containers keep their data, so a stale schema can appear after switching to a branch with different migrations. To avoid that, enable the repository's git hooks once: `git config core.hooksPath .githooks`. After a checkout or pull that changes migrations, they remove the reused containers automatically. To do it by hand, run `scripts/reset-test-containers.sh`; it targets Testcontainers' own label, so your Compose database is never touched. A rebase does not trigger the hooks, so run the script yourself if a rebase changed migrations. `backend/gradle.properties` turns on the Gradle build and configuration caches and caps the daemon's memory.

## Quality harness

- `scripts/verify.sh` checks the side that changed (backend `./gradlew check`; frontend lint, types, format, tests). Claude Code runs it as a `Stop` hook ([ADR-0023](docs/adr/0023-verify-before-done.md)); you can run it by hand, or force sides with `VERIFY_SIDES="backend frontend"`.
- The read-only `reviewer` subagent in `.claude/agents/` reviews a diff before a PR is opened ([ADR-0021](docs/adr/0021-reviewer-subagent.md)).
- PRs that touch migrations, security or identity code, Spring config, test resources, the OpenAPI spec, ADRs, `docs/spec.md`, dependencies, the Dockerfile, `frontend/src/auth/`, git hooks, `scripts/` or the harness itself, and PRs that delete a test file, get the `needs-architect` label. Auto-merge is switched off for them, so only the architect merges them. The rest auto-merge once `all-checks` passes ([ADR-0022](docs/adr/0022-path-gating-and-auto-merge.md)).
- **`hold` label:** add it to any PR to stop auto-merge. The gate then keeps auto-merge off, and on a PR it would otherwise let merge it leaves the labels alone (a PR that touches gated paths still gets `needs-architect`). Remove `hold` to release it. Create the label once: `gh label create hold --color FBCA04 --description "Architect hold: no auto-merge"`.
- `bash scripts/test-harness.sh` tests the gated-path list, `verify.sh`, the stray-byte scan and the preflight freshness check; `.githooks/pre-commit` (enabled with `core.hooksPath`) runs the same scan on staged scripts, hooks and workflows; CI runs it as the `harness` job.
- Status utilities (each prints a few lines): `scripts/pr-status.sh [N...]` (your open PRs, or the given ones), `scripts/watch-pr.sh N` (waits for checks, then one line), `scripts/repo-status.sh` (required checks, `strict`, labels, recent CI and gate runs), `scripts/pr-preflight.sh [diff-file]` (size, whether the gate would label the PR, behind-count, whether the reviewer has seen the current diff; optionally saves the diff for the reviewer; `--reviewed` records a clean review) and `DEMO_URL=... scripts/demo-check.sh` (one probe of the hosted demo; never retries).

**Security notes for the scripts and hooks**

- The scripts parse the gate's patterns with `sed` and never run text as code. Arguments that reach `gh` or `curl` are validated (numeric PR numbers; `demo-check` accepts only a plain public http(s) host, with no credentials, query string or private address). Text from GitHub or git (branch names, titles, commit subjects) is reduced to printable ASCII and cut at 200 characters before it is printed. `scripts/test-harness.sh` is a tripwire for regressions: it fails on `eval`, `bash -c` or sourcing a process substitution in a script, on a `${{ }}` expression inside a workflow `run:` or `script:` block (it is tested against bad samples), and on stray control or non-ASCII bytes in scripts. It is a tripwire, not a proof.
- The gate workflow reads only the changed-file list and labels through the API. It never checks out or runs PR code, event data reaches it through environment variables, it matches paths ignoring letter case (the developer machine is Windows), and a broken path pattern makes it fail and switch auto-merge off instead of treating the PR as ungated.
- **Green CI on a PR that edits `scripts/`, `.github/` or `ci.yml` proves nothing about the gate.** CI runs that PR's own copy of the harness, so a weakened gate can pass its own checks. As a floor, the `harness` job also runs `main`'s copy of the harness against the PR's tree (ADR-0027), but a PR can still edit `ci.yml` to remove that step. The real gate runs from `main` until the merge; after the merge the changed version is the gate. The architect must read those diffs, which is why they are gated.
- **Trust boundary (local):** checking out an untrusted branch is enough to run its code if any of these are enabled. Git runs `.githooks/post-checkout` from the new tree as soon as `gh pr checkout`, `git switch` or `git worktree add` finishes (once `core.hooksPath` is set), and the Stop hook (`.claude/settings.json`, `scripts/verify.sh` and the build, lint and test tools they start) runs the branch's code. A branch can also plant `CLAUDE.md`, `.claude/agents/*.md` or `.mcp.json` to steer the agent or add tool servers. Review untrusted PRs with `gh pr diff N`, never by checking them out. The `needs-architect` gate keeps such changes out of `main`; it does not protect a machine that has the branch checked out.

**One-time repository setup (architect, run once, replace `OWNER/REPO` if needed):**

```bash
# 0. Allow the pull_request_target trigger. GitHub restricts it on public repositories by default, and the
#    gate workflow uses it. Observed: every gate run ended in startup_failure, so the required `gate` check never
#    reported and every PR was blocked; the restriction is the believed cause, not yet confirmed by a successful
#    run. Fix: create an Actions policy that allows the pull_request_target event for this repository
#    (Settings, Actions, Policies; setting names may differ for personal-account repositories).
#    Docs: https://docs.github.com/en/actions/reference/security/securely-using-pull_request_target
#    After setting it, re-run the gate (close and reopen a PR) and confirm a `gate` check appears.
#
# 1. Allow auto-merge on the repository.
gh repo edit OWNER/REPO --enable-auto-merge

# 2. Require the aggregate check and the gate before anything merges into main.
#    Run this only if main already has classic branch protection (otherwise it returns 404; create the rule
#    under Settings, Branches instead). It REPLACES the list of required checks, so the old ones
#    (backend, frontend, dependency-check) are dropped; all-checks covers them. Other protection settings are kept.
#    strict=true is "Require branches to be up to date before merging": the PR's checks then ran on exactly what
#    lands on main, which matters because a merge made with the Actions token may not start CI on main. The cost: when
#    another PR merges first, an auto-merging PR waits until its branch is updated (`gh pr update-branch NUMBER`).
#    It does nothing if the repository uses rulesets: add the two checks and the up-to-date rule to the ruleset instead.
gh api -X PATCH repos/OWNER/REPO/branches/main/protection/required_status_checks \
  -F strict=true -f 'contexts[]=all-checks' -f 'contexts[]=gate'
```

Check the names under Settings, Branches after the first PR runs; a required check that never reports blocks every merge. Auto-merge only works while at least one check is required. The gate creates the `needs-architect` label by itself.

## API contract

[`docs/api/openapi.json`](docs/api/openapi.json) is generated and committed. After changing the API:

```bash
cd backend && ./gradlew test -Dopenapi.update=true
cd ../frontend && pnpm api:generate
```

## Errors

Every error is an RFC 9457 problem (`application/problem+json`) with `code`, `requestId` and, for validation failures, `errors[]`. Each response carries `X-Request-Id`, which also appears in the JSON logs.

## Deploy

The [`Dockerfile`](Dockerfile) builds the frontend into the Spring Boot application, which serves both (ADR-0009). Render builds it from `main`; set the variables in [`.env.example`](.env.example) and use `/actuator/health/liveness` as the health check path.

## Layout

| Path | Contents |
| --- | --- |
| `backend/` | Spring Boot modular monolith |
| `frontend/` | React and TypeScript app |
| `docs/` | Spec, decision records, API contract |
| `compose.yaml` | Local Postgres, Redis and Mailpit |
