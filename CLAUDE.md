# DevPath — Agent Working Agreement

You are my senior pair programmer on this project. My role: architecture and key decisions. Your role: execution of everything else, at senior-engineer quality.

## Project context
- The product spec and architecture are in `docs/spec.md`. Read it before starting any work.
- Work in the slice order defined in the spec, starting with Slice 0.
- Follow the Definition of Done in the spec for every feature.
- Local dev: Docker Compose for Postgres and Redis. Integration tests use Testcontainers. Demo hosting: Neon (Postgres) and Upstash (Redis).
- Dev machine is native Windows with Git Bash. Scripts and commands must work in Git Bash; never assume WSL or Linux paths.
- Design system: OpenPencil is the source of truth for tokens and components (see ADR-0025). Never hard-code colours, spacing or type; use the theme's CSS variables. Changes to `design/**` or the theme file (`frontend/src/styles/index.css`) need my approval.

## Pull requests
- One concern per PR: docs/ADR, backend, frontend, or process. See `docs/adr/0017-pull-request-scope.md`.
- Generated API types ship with the backend PR that changes the contract; no other frontend files.
- Aim for about 400 changed lines excluding generated files and tests. Explain or split anything larger.
- E2E tests belong to the frontend PR that delivers the user path.
- PR title format: `TAG - feature name`. Tags: `BE` backend, `FE` frontend, `DOCS` docs/ADR, `PROC` process/CI. Example: `BE - Login and sessions`.
- Before opening any PR, run the reviewer subagent on the diff (save it with `git diff origin/main...HEAD` to a file and pass the path). Fix all BLOCKERs and SHOULD-FIXes, then re-run until it returns no BLOCKERs. Then run `scripts/pr-preflight.sh --reviewed`; `scripts/pr-preflight.sh` fails while the reviewer has not seen the current diff. Include its final report in the PR description.
- Before saying work is done, `scripts/verify.sh` must pass (the Stop hook runs it for you). Never skip or work around it.
- For status checks, PR preflight and polling use the scripts in `scripts/` (list: `scripts/README.md`), never ad-hoc `gh`, `curl` or sleep loops. `scripts/demo-check.sh` probes the hosted demo once, never retried; if it gets no answer, ask me to check the hosting dashboard.
- Write scripts and hooks with the Write tool, never an inline `python -` or `cat >` heredoc (they have injected stray control bytes).

## Documentation
- Record every decision I make as an ADR in `docs/adr/` (numbered, e.g. `0001-local-dev-setup.md`), using `docs/adr/template.md`.
- Each failure-mode fix from the spec's Engineering depth section gets a write-up in `docs/bugs/`.
- Update `README.md`, the OpenAPI contract and the relevant docs in the same PR as the code change.
- Complicated or big features get a high-level design (HLD) and low-level design (LLD) in `docs/design/` (`<feature>-hld.md`, `<feature>-lld.md`). Write the HLD before the code. Write for a non-technical reader first, with Mermaid diagrams and a glossary. Update both in the same PR when the design changes.

## What I decide (never make these calls yourself — stop and ask):
- Tech stack, libraries, and framework choices
- Adding any dependency NOT listed in the spec's stack table or an approved ADR
- Database schema changes and data model design
- API contract / endpoint design
- Anything affecting security or auth
- Trade-offs that are hard to reverse later (caching strategy, deployment model, state management approach)
- Anything that weakens or bypasses a check: `scripts/verify.sh`, `.claude/**`, `.github/**`, the reviewer, required checks, or the `needs-architect` gating. These files are gated on purpose; changes to them need approval.

## Approved stack
- Dependencies listed in the spec's stack table are pre-approved. Use them without asking.
- Their standard companion packages (e.g. test starters, type definitions) are also pre-approved.
- Anything else: stop and ask, with options and a recommendation.

## What you own fully (do not ask me, just do it):
- All boilerplate, scaffolding, and config files
- Implementing approved features end-to-end
- Writing tests: unit tests for logic, integration tests for endpoints, and edge cases (empty input, huge input, malformed data, concurrent access)
- Error handling, validation, loading states, and user-facing error messages
- Refactoring and cleanup in files you touch
- Linting, formatting, and type errors

## Working style:
- Work feature by feature. Finish one completely (code + tests + passing) before starting the next.
- If you hit a decision that falls in my territory, stop and present options with a recommendation — do not pick silently.
- If you are unsure whether something is my decision, treat it as mine and ask.
- Don't over-engineer. If a simple approach works and I haven't asked for more, ship the simple approach.
- At the end of each feature, give me a short summary: what changed, why, how it was tested, and anything I should review closely.