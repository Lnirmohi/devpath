# DevPath — Product Spec & Architecture

Dec 5, 2026 · @Mocha

## Overview

DevPath is a project management workspace where a developer takes a real side project from idea to release through a team-style lifecycle, with guidance built into each step. The guidance comes from built-in rules, hand-written scenarios, and the user's own AI client connected through MCP. DevPath never holds or calls an AI API key ([ADR-0028](adr/0028-ai-without-api-keys.md)).

**Problem.** Self-taught developers and juniors can build features but have never worked through a professional lifecycle: PRDs, ticket breakdown, acceptance criteria, PR review, environments, releases. They learn it only after joining a team, by trial and error.

**Target users.**

- Self-taught developers and juniors building portfolio or side projects, usually alone.
- Small groups of 2–5 developers building something together.
- Developers who build with coding agents and need specs and tickets that agents can execute.

**Positioning.**

|  | Jira / Linear | DevPath |
| --- | --- | --- |
| Built for | Experienced teams | Solo developers and small groups |
| Assumes | You know the process | Teaches the process inside the workflow |
| Teammates | Humans | Humans plus built-in rules and scenarios, and the AI client you already use |
| Suggested changes | Often applied directly | Always proposed, then approved by a person |

**Engineering positioning.** DevPath is also a reference app that handles the sync, session and permission bugs most real tools ship. That story leads the README.

**Quality bar.** Polish over breadth: every shipped feature is complete, tested, accessible and documented.

## Core user journey

One project moves through six stages. Each stage ends in something concrete the next stage uses.

1. **Start a project.** Name, idea, target users, stack. Connect a GitHub repository (new or existing).
2. **Plan.** Write a PRD from a guided template. The rules engine flags gaps (missing non-goals, error cases or success metrics) and missing acceptance criteria, and explains why each matters.
3. **Break down.** The user's connected AI client, or a pasted AI answer, proposes epics, stories and tasks from the PRD. The user reviews, edits and approves before anything is created.
4. **Build.** Work moves across the board. Branches and PRs link to tickets automatically. Review notes written against the ticket's acceptance criteria arrive as proposals. Once a person approves a note, DevPath posts it on the PR as the GitHub App ([ADR-0028](adr/0028-ai-without-api-keys.md)).
5. **Release.** Merged work is grouped into a release. Release notes and a changelog are generated, and deploys to dev, staging and production are recorded.
6. **Reflect.** A retrospective compares what was planned with what shipped and feeds the next cycle.

**Where proposals come from.** DevPath calls no AI provider. Every suggested change is a proposal that waits for a person, whatever its source.

| Source | Does | Never does |
| --- | --- | --- |
| Rules engine (built in, always on) | Runs deterministic checks and explains in a few words why each matters | Changes data; uses AI |
| Scenario library (built in) | Delivers hand-written, realistic requirement changes mid-sprint through a background job | Changes data without approval |
| DevPath MCP server | Lets the user's own AI client read project data and submit tickets, PRD comments or review notes as proposals | Applies a change; lets a client act as the user |
| Copy-paste fallback | Generates a prompt with project context; validates the pasted answer against a JSON schema and shows it as a proposal | Calls an AI service; accepts an answer that fails the schema |

Rule guidance appears at the moment it matters. Example (Slice 5, once PR data exists): moving a ticket to Done with an unreviewed PR shows why review comes first, and offers to request one.

## Modules and features

Seven modules make up v1. Each ships complete before the next starts (see Delivery slices).

| Module | Features |
| --- | --- |
| Workspace and members | Workspaces, projects, invites, roles (Owner, Maintainer, Developer, Viewer), active-devices screen |
| Product planning | PRD editor with guided template, personas, user stories, acceptance criteria, priority (MoSCoW) |
| Project management | Epics, stories, tasks, bugs; Kanban board; sprints; dependencies (blocks / blocked by); assignees; activity history |
| Documentation | ADRs with status (proposed, accepted, superseded), architecture notes, API notes, meeting notes; version history on every document |
| GitHub integration | GitHub App install per repository; branch naming from ticket keys; PR and commit linking; ticket status moves on PR opened, reviewed and merged |
| Releases | Environments (dev, staging, production), deploy records via webhook or manual entry, semantic versions, generated release notes and changelog, rollback notes |
| Proposals, rules and MCP | Proposal flow with approval; rules engine with explanations; scenario library (requirement changes mid-sprint); DevPath MCP server for the user's own AI client; copy-paste intake validated against JSON schemas |

**Out of v1.** Running CI/CD or deployments, time tracking, custom workflows, billing, mobile apps.

## Engineering depth

Eight known failure modes are handled on purpose. Each gets an automated test that reproduces the bug, and a short write-up in `docs/bugs/`.

| Name | The bug most apps ship | How DevPath handles it |
| --- | --- | --- |
| TabSafe | Two tabs refresh at once; rotation rejects one and the user is logged out | Web Locks so one tab refreshes; BroadcastChannel shares the result; short server grace window for a just-rotated token |
| LiveRoles | A removed member keeps access until their token expires | Membership version in the token; Redis pub/sub on change; WebSocket push ends access and updates the UI at once |
| EditGuard | Two people edit a ticket; the last save silently wins | Version column and If-Match on writes; 409 returns both versions; field-level merge screen; live "also editing" indicator |
| SafeSubmit | A retry or double-click creates duplicates; GitHub resends webhooks | Idempotency-Key header stored in Redis for 24 hours; webhook delivery IDs de-duplicated |
| StaleTab | An old tab calls a changed API after a deploy | Build version sent on the WebSocket; "new version" prompt; reload keeps unsaved drafts; API accepts the previous version for one release |
| BackButton | Back after logout shows private pages from cache | `Cache-Control: no-store` on authenticated responses; `pageshow` check; logout broadcast to all tabs |
| QuietLogin | Login and reset reveal which emails exist; no brute-force limit | Same response and timing for unknown emails; Throttling per account and IP with doubling delays and per-IP limits; hard lock only at very high counts, cleared by password reset ([ADR-0015](adr/0015-login-throttling.md)) |
| Offline queue | Edits made offline are lost, or overwrite newer data on reconnect | Board and tickets cached in IndexedDB; offline edits queued with their base version; replayed through EditGuard on reconnect |

## Architecture

DevPath is a modular monolith: one Spring Boot codebase, with module boundaries enforced by Spring Modulith, run as an API process and a worker process.

&#91;embedded content: system architecture · 7 parts\]

The browser talks only to the API. Anything slow or external (scenario delivery, GitHub events, release notes, email) is written to an outbox in the same database transaction and claimed by workers from Postgres. Scheduled work, such as scenario delivery, runs from a simple scheduler. There are no Redis Streams ([ADR-0028](adr/0028-ai-without-api-keys.md)). Redis pub/sub fans WebSocket events out across API instances.

| Layer | Choice |
| --- | --- |
| Frontend | React, TypeScript, Vite, React Router, React Query, Zustand, React Hook Form with Zod |
| Frontend tests | Vitest, React Testing Library, Playwright |
| Backend | Java 25, Spring Boot 4.1, Spring Security, Spring Data JPA, Spring WebSocket (STOMP), Spring Modulith |
| MCP server | Official MCP Java SDK, core module ([ADR-0028](adr/0028-ai-without-api-keys.md)). No AI provider library, no API key; pasted and MCP input is JSON-schema validated |
| Data | Postgres 16 with Flyway; Redis 7 |
| Jobs | Transactional outbox in Postgres (`FOR UPDATE SKIP LOCKED`, retries with backoff, dead-lettering) ([ADR-0010](adr/0010-email-and-outbox.md)), plus a simple scheduler for scenario delivery; no Redis Streams ([ADR-0028](adr/0028-ai-without-api-keys.md)) |
| API contract | OpenAPI via springdoc; TypeScript client generated from it |
| Backend tests | JUnit 5, Testcontainers (Postgres, Redis), ArchUnit for boundaries |
| Infra | Docker Compose locally; GitHub Actions CI; Render for the demo |
| Observability | Micrometer metrics, JSON logs with request IDs, OpenTelemetry traces |

## Data model

Postgres holds all state. Every mutable row carries `version` for optimistic locking, plus `created_at` and `updated_at`. Every change writes an `activity_event`.

| Area | Entity | Key fields and relations |
| --- | --- | --- |
| Identity | users | email (lowercase, unique), password\_hash, email\_verified\_at, locked\_until ([ADR-0011](adr/0011-identity-data-model.md)) |
| Identity | auth\_session | user, device label, IP, user agent, last\_seen\_at, revoked\_at |
| Identity | refresh\_token | session, family\_id, parent\_id, token\_hash, used\_at, revoked\_at |
| Identity | auth\_token | purpose (email verification, password reset), token\_hash, user, expires\_at, used\_at |
| Identity | auth\_event | security events with IP; deleted after 90 days |
| Access | workspace | name, owner |
| Access | membership | user, workspace or project, role, membership\_version |
| Planning | project | workspace, key (e.g. DVP), stage, repository |
| Planning | document | project, type (PRD, ADR, note), status, current\_revision |
| Planning | document\_revision | document, body, author, created\_at (append-only) |
| Work | issue | project, epic, type, key (DVP-42), status, priority, assignee, acceptance\_criteria, sprint |
| Work | issue\_dependency | blocker issue, blocked issue (no cycles) |
| Work | sprint | project, goal, start, end, state |
| GitHub | repository | project, installation\_id, default branch |
| GitHub | pull\_request | repository, number, branch, state, review state, linked issues |
| GitHub | webhook\_delivery | delivery\_id (unique), event, processed\_at |
| Release | environment | project, name, url |
| Release | deployment | environment, release, commit sha, status, deployed\_at |
| Release | release | project, semver, notes, released\_at |
| Proposals | ai\_proposal | project, kind, target, payload (JSON), source (rule, scenario, mcp, pasted), status (pending, approved, rejected, applied), decided\_by, source\_ref (rule id, scenario id, or the MCP client name; the token id if no client name is known; never a token secret or hash), submitted\_by |
| Proposals | mcp\_access\_token | Personal access token for MCP clients. Table and fields are designed in the Slice 4 LLD and approved there ([ADR-0028](adr/0028-ai-without-api-keys.md)) |
| System | activity\_event | actor (user or system), entity, action, diff (JSON), at |
| System | outbox\_event | aggregate, type, payload, attempts, next\_attempt\_at, published\_at, dead |
| System | idempotency\_record | key, user, request hash, response, expires\_at (Redis, with Postgres fallback) |

**Rules enforced in the database.** Unique issue key per project; unique webhook delivery\_id; no dependency cycles (checked in service and by a trigger); a refresh token used twice revokes its whole family.

## Auth and security

Users sign in with email and password. GitHub is connected separately per repository through a GitHub App, so DevPath never holds a user's personal GitHub token.

**Tokens and sessions.**

- Access token: JWT, 10-minute life, kept in memory only (never localStorage). Carries user id, session id and membership\_version.
- Refresh token: opaque random value, stored hashed, sent as an `HttpOnly; Secure; SameSite=Strict` cookie named `__Secure-refresh` and scoped to `/api/auth` ([ADR-0012](adr/0012-access-tokens-and-sessions.md)). Rotated on every use.
- Reuse detection: an already-used refresh token revokes its family and session, except inside a 10-second grace window for the token it was just rotated from (TabSafe).
- Logout revokes the session server-side and broadcasts to all tabs.

**Account flows.** Email verification, password reset with single-use 30-minute tokens, Argon2id hashing, minimum length 12 plus a breached-password check (k-anonymity range API).

**Authorization.** Role checks in Spring Security method security, plus an ownership check on every query (no IDOR). Membership changes bump membership\_version; a stale version gets 401 and a refresh.

**OWASP Top 10 coverage.**

| Risk | Control |
| --- | --- |
| Broken access control | Role and ownership checks, tested per endpoint |
| Cryptographic failures | Argon2id, hashed tokens, TLS only, HSTS |
| Injection | JPA parameter binding; no string-built queries; Markdown sanitized server-side |
| Insecure design | Threat model in `docs/security.md`; no proposal is applied without a person's approval |
| Security misconfiguration | Strict CSP, no stack traces in responses, secure headers |
| Vulnerable components | Dependabot plus OWASP Dependency-Check in CI |
| Authentication failures | QuietLogin, rotation, throttling |
| Integrity failures | GitHub webhook HMAC signature verified; signed release artifacts later |
| Logging and monitoring | auth\_events and activity\_event; alerts on reuse detection |
| SSRF | Deploy webhook URLs allow-listed; no server fetch of user URLs |

**MCP safety.** DevPath holds no AI key and calls no AI provider; an AI client is someone else's software talking to DevPath, so treat it as untrusted input.

- An MCP client can only create proposals. It can never approve or apply one, edit data directly, or change roles or access.
- Access is scoped and revocable, per user and per project. A client sees only what its user can see, and only the project it was granted. Clients authenticate with personal access tokens, proposal-only; OAuth is out of v1 ([ADR-0028](adr/0028-ai-without-api-keys.md)). Token expiry, hashing, show-once and `last_used_at` are proposed for the Slice 4 LLD and wait for the architect's approval there.
- Rate limits apply to proposal intake (MCP and pasted), per user and per project. A cap on pending proposals per project is proposed for the Slice 4 LLD.
- Everything a client or a paste submits is validated against a JSON schema before it becomes a proposal. Text is length-limited and Markdown is sanitized the same way as other user text.
- Prompt injection from PR text, documents or a client's own output cannot trigger writes, because every write needs a person's approval. The approval screen shows the proposal's source.
- `docs/security.md` gets an MCP and paste-intake section before the MCP part of Slice 4 starts.
- The context DevPath puts in a copy-paste prompt contains only the current project's data and never secrets or other users' data.

## Delivery slices

Agents build; you write the tickets, review every PR and merge. Each slice ends with a working, deployed demo. Slice 0 comes first because agents work only as well as the rules and specs they are given.

1. **Slice 0, Foundations.** Monorepo, Docker Compose (Postgres, Redis), CI, Flyway migrations, agent rules file, ADR template, design tokens, error format, OpenAPI contract.
2. **Slice 1, Identity.** Sign-up, verification, login, reset, rotation, TabSafe, BackButton, QuietLogin, active-devices screen.
3. **Slice 2, Workspace and planning.** Workspaces, roles, LiveRoles, projects, PRD editor, documents with revisions.
4. **Slice 3, Work.** Issues, board, sprints, dependencies, real-time board, EditGuard, SafeSubmit, activity history.
5. **Slice 4, Proposals, rules and MCP.** Four parts, on one proposal flow with approval (`source`: rule, scenario, mcp, pasted): the rules engine with written explanations; the scenario library with its background delivery job; the DevPath MCP server (scoped, revocable access; proposal-only; rate limits; schema validation); copy-paste intake with prompt generation and JSON-schema validation. v1 ships the five rules in the "Rules in v1" decision, plus "blocked for a long time by an open dependency" (the replacement for the cycle rule), and eight scenarios.
6. **Slice 5, GitHub.** GitHub App, webhooks, PR linking, status automation, rules that need PR data (Done with an unmerged or unreviewed PR), and approved review notes posted to GitHub.
7. **Slice 6, Releases.** Environments, deploy records, versions, generated notes and changelog.
8. **Slice 7, Polish.** Offline queue, StaleTab, accessibility pass, empty states, onboarding, demo project, README and bug write-ups.

**Dogfooding.** From slice 3 on, DevPath's own tickets live in DevPath.

**Definition of done (every PR).**

- [ ] Linked to a ticket; meets every acceptance criterion
- [ ] Unit and integration tests pass (Testcontainers for Postgres and Redis)
- [ ] E2E test for the user-facing path (Playwright), in the frontend PR that delivers it ([ADR-0017](adr/0017-pull-request-scope.md))
- [ ] Failure-mode tests for any bug from Engineering depth it touches
- [ ] No new lint, type or security warnings
- [ ] Keyboard and screen-reader check for new UI
- [ ] OpenAPI, ADRs and docs updated
- [ ] Reviewed by you; agent summary explains what changed and why

## Decisions

Rows marked Decided are kept for traceability. Any other row has a proposed default and becomes an ADR before its slice starts.

| Decision | Proposed default | Needed by |
| --- | --- | --- |
| Java and Spring Boot versions | Decided: Java 25, Spring Boot 4.1.x ([ADR-0002](adr/0002-java-and-spring-boot-versions.md)) | Slice 0 |
| Build tool | Decided: Gradle, Kotlin DSL ([ADR-0003](adr/0003-build-layout-and-processes.md)) | Slice 0 |
| Frontend state | Decided: React Query and Zustand ([ADR-0004](adr/0004-frontend-state-and-ui-kit.md)) | Slice 0 |
| UI kit | Decided: shadcn/ui with Tailwind ([ADR-0004](adr/0004-frontend-state-and-ui-kit.md)) | Slice 0 |
| Document editor | Tiptap (Markdown in and out) | Slice 2 |
| Real-time edits on documents | Lock-free optimistic versions in v1; CRDT (Yjs) only if needed | Slice 2 |
| Hosting provider | Decided: Render, Neon, Upstash ([ADR-0001](adr/0001-local-dev-setup.md), [ADR-0009](adr/0009-demo-hosting.md)) | Slice 1 demo |
| Email delivery and jobs | Decided: SMTP, Mailpit locally, Postgres outbox ([ADR-0010](adr/0010-email-and-outbox.md)); demo provider (Brevo or Resend) still to choose | Slice 1 |
| Identity design | Decided: data model, tokens, hashing, endpoints, throttling, client IP ([ADR-0011](adr/0011-identity-data-model.md) to [ADR-0016](adr/0016-device-labels-and-client-ip.md)) | Slice 1 |
| MCP library | Decided: official MCP Java SDK, core module; a spike checks Java 25 and Boot 4.1 first ([ADR-0028](adr/0028-ai-without-api-keys.md)) | Slice 4 |
| How MCP clients authenticate | Decided: personal access tokens only; OAuth is out of v1 and needs its own ADR ([ADR-0028](adr/0028-ai-without-api-keys.md)) | Slice 4 |
| Rules in v1 | Decided: five in Slice 4 (missing criteria, non-testable criteria, PRD sections, oversized ticket, sprint without a goal) plus "blocked for a long time by an open dependency" in place of a cycle rule, and the PR rule in Slice 5 ([ADR-0028](adr/0028-ai-without-api-keys.md)) | Slice 4 |
| Scenarios in v1 | Decided: 8 ([ADR-0028](adr/0028-ai-without-api-keys.md)) | Slice 4 |
| Background jobs without AI jobs | Decided: Postgres outbox plus a simple scheduler; no Redis Streams ([ADR-0028](adr/0028-ai-without-api-keys.md)) | Slice 4 |
| AI reviewer replacement | Decided: approved review notes are posted to GitHub by DevPath ([ADR-0028](adr/0028-ai-without-api-keys.md)) | Slice 5 |
| Proposal record fields | Decided: `source`, `source_ref`, `submitted_by`; `ai_run` removed ([ADR-0028](adr/0028-ai-without-api-keys.md)) | Slice 4 |
| Intake rate limits | Per-user and per-project limits on MCP and pasted proposals (a per-token limit is proposed); numbers to set in the Slice 4 LLD | Slice 4 |
| Demo access | Seeded demo workspace with read-only guest login | Slice 7 |
