# ADR-0028: AI without API keys

- **Status:** Accepted
- **Follow-up decisions (a) to (g):** decided by the architect on 2026-12-18; see "Decisions" below.
- **Date:** 2026-12-18

## Context

The spec had DevPath call an AI provider (Spring AI behind an `AiProvider` interface, Anthropic first) for the PM, the reviewer and the mentor. That needs an API key and a token budget. Either DevPath holds a key (a secret to protect, and a cost that grows with users), or each user hands over their own key (a secret to store for them).

## Decision

DevPath never holds or calls an AI API key: not a user's, not the maintainer's. No AI provider is called from the DevPath backend.

"AI proposes, a person approves" stays. Every change still arrives as a proposal (`ai_proposal`) that waits for a person. What changes is where proposals come from. There are four sources:

1. **Rules engine** (built in, always on). Deterministic checks, each with a short written explanation of why it matters. It replaces the AI mentor and the AI PRD review. Candidate rules (the v1 set is decision (c) below): ticket without acceptance criteria; criteria that are not testable statements; PRD missing non-goals, error cases or success metrics; ticket moved to Done with an unmerged or unreviewed PR; oversized ticket; dependency cycle; sprint without a goal.
2. **Scenario library** (built in). Hand-written, realistic requirement changes delivered mid-sprint by a background job. It replaces the AI PM's practice mode.
3. **DevPath MCP server** (the headline AI feature). DevPath exposes its projects through MCP. Users connect their own AI client (Claude, ChatGPT, Claude Code and others) under their own subscription. The client reads project data and submits tickets, PRD comments or review notes as proposals. It can never apply a change.
4. **Copy-paste fallback.** DevPath generates a prompt with the project context. The user pastes it into any AI chat and pastes the answer back. DevPath validates it against a JSON schema and shows it as a proposal.

## Options considered

| Option | For | Against |
| --- | --- | --- |
| Platform key held by DevPath | Works with no setup | Token cost grows with users; a secret to guard; needs a budget and abuse limits |
| Bring-your-own-key, stored by DevPath | Users pay their own tokens | DevPath stores users' secret keys; a breach leaks them |
| In-browser models | No key and no server cost | Weak output, large downloads, poor fit for the PRD and ticket work |
| Rules, scenarios, MCP and copy-paste (chosen) | No keys, no token cost; users keep their own subscription; rules and scenarios work for everyone | The best AI help depends on the user connecting a client; hand-written content needs upkeep |

## Consequences

- Spring AI, `AiProvider`, the per-workspace token budget and the `ai_run` table leave the spec. Redis Streams were planned for AI jobs (ADR-0010); decision (e) below drops Redis Streams from the plan.
- Every source writes the same `ai_proposal`, with a `source` of `rule`, `scenario`, `mcp` or `pasted`. The approval step is the one safety control, and it is the same for all four.
- The MCP server is a new attack surface that faces other people's software. Its safety rules are in the spec ("MCP safety") and its authentication is personal access tokens, decision (b).
- `docs/security.md` still lists AI features as out of scope. The threat model gets an MCP and paste-intake section before the MCP part of Slice 4 starts; the safety rules in the spec are its starting point.
- Prompt injection stays harmless to data: text from a PR, a document or an AI client can only create a proposal. A person still reads it before anything changes.
- The AI reviewer posting PR comments is gone. Review notes now come in as proposals (decision (f) below).
- Superseded in part: ADR-0002 (the Spring AI version line) and ADR-0010 (Redis Streams for AI jobs).

## Decisions

The options and trade-offs behind each follow-up decision, with the architect's choice. Each is also reflected in the spec.

### (a) MCP library

| Option | For | Against |
| --- | --- | --- |
| Official MCP Java SDK, core module | The reference implementation; its documentation says the core module includes Streamable HTTP transports that need no web framework (source 1; to verify) | Not Spring-aware; DevPath wires it into Spring MVC and the security chain itself |
| Spring AI MCP server starter | Spring-native configuration; Streamable HTTP is opt-in by property (source 2) | Brings the Spring AI project back into the stack just removed. Spring AI's documentation says that since 2.0 the Spring transports ship in Spring AI, not in the SDK (source 2; to verify) |
| Hand-written JSON-RPC over HTTP | No new dependency | DevPath tracks protocol changes itself; easy to get wrong |

**Recommendation at the time:** the official MCP Java SDK, core module. A spike checks that its current release works with Java 25, Spring Boot 4.1 and Jakarta Servlet 6.1; this was not verified when written.

**Decided: the official MCP Java SDK, core module** (release 2.2.1 per Maven Central's metadata, 2026-12-10; the sources below were not checked against full pages). A short spike checks Java 25, Spring Boot 4.1 and Servlet compatibility before Slice 4 builds on it. If it fails, this returns to the architect.

### (b) How MCP clients authenticate to DevPath

This was a security decision, so no recommendation was made. The MCP authorization spec version matters here; the most recent dated version found was 2026-07-28 (source 3), and it differs from the 2025-11-25 version on client registration. This was read from search snippets, not the full pages.

| Option | For | Against |
| --- | --- | --- |
| OAuth 2.1 as the MCP authorization spec describes (DevPath as protected resource, with an authorization server) | The standard flow; hosted chat clients that connect to remote servers generally expect it; short-lived tokens with consent screens | The most work and the most surface: an authorization server, client registration, consent, token storage and refresh. It likely needs a new dependency (for example Spring Authorization Server) or hand-built endpoints |
| Per-user personal access tokens | Simple; works with clients that send a fixed header (Claude Code and similar); one revoke button per token | Long-lived bearer secrets that users paste into client config; may not work with hosted chat clients that only speak OAuth; leaks last until revoked |
| Both: tokens first, OAuth later | Ships sooner; OAuth can follow if hosted clients matter | Two systems to secure and test eventually; the token design should not block OAuth |

What the choice turned on: whether the demo must work with hosted chat clients (not only coding agents); and how much authorization-server code the maintainer will own.

**Decided: personal access tokens only.** OAuth is out of v1.

- Hosted chat clients that connect only through OAuth are out of scope for v1. Coding agents that send a header, and the copy-paste fallback, cover the use. Adding OAuth later needs its own ADR.
- Carried over from the earlier spec: access is scoped, revocable, per user and per project; proposal-only; rate limited on intake; input schema-validated.
- **Proposed for the Slice 4 LLD, not yet approved by the architect:** an expiry on every token; tokens stored hashed and shown once at creation; a `last_used_at` field; intake limits that also apply per token; a cap on pending proposals per project.
- The token entity and its fields are designed in the Slice 4 LLD, for the architect's approval. It is security-sensitive, so it is gated like identity code.

### (c) Rules that ship in v1

| Option | For | Against |
| --- | --- | --- |
| All seven listed rules | Complete story | Two depend on later slices (a PR rule needs Slice 5), and the dependency-cycle rule can never fire, because the database already refuses cycles |
| Rules whose data exists by Slice 4, the rest as each slice lands | Ships finished work only | The PR rule waits for Slice 5 |

**Recommendation at the time:** in Slice 4 ship: missing acceptance criteria; criteria that are not testable (a simple wording check with a clear explanation); PRD missing non-goals, error cases or success metrics; oversized ticket; sprint without a goal. Ship "Done with an unmerged or unreviewed PR" in Slice 5. Drop "dependency cycle" as a rule and replace it with "blocked for a long time by an open dependency". Cycles are already blocked in the database.

**Decided: the recommendation.**

### (d) Scenarios in v1

| Option | For | Against |
| --- | --- | --- |
| 4 | Small to write and test | Repeats within two sprints |
| 8 | Covers a mix (scope change, bug, dropped feature, deadline, dependency) without repeating soon | Eight hand-written, reviewed pieces |
| 12 or more | Long replay value | Writing and review cost with little v1 gain |

**Recommendation at the time:** 8.

**Decided: 8.**

### (e) Background jobs after AI jobs are gone

ADR-0010 planned Redis Streams for AI jobs from Slice 4. Scenario delivery is one scheduled job.

| Option | For | Against |
| --- | --- | --- |
| Keep the Postgres outbox only | Already built and tested; one fewer moving part | A scheduled job is not an outbox event; needs a small scheduler |
| Add Redis Streams as planned | Matches ADR-0010 | No remaining need that justifies it |

**Recommendation at the time:** keep the Postgres outbox, add a simple scheduler for scenario delivery, and drop Redis Streams from the plan unless a later need appears.

**Decided: the recommendation.** This supersedes the Redis Streams part of ADR-0010.

### (f) What replaces the AI reviewer's PR comments

The decision names review notes as something an MCP client can submit but does not say what happens to them. This ADR and the spec assume: a review note is a proposal; once a person approves it, DevPath posts it on the GitHub PR as the GitHub App.

| Option | For | Against |
| --- | --- | --- |
| Approved review notes are posted to GitHub by DevPath (assumed) | Keeps the old reviewer outcome; one approval step | A person approves text written by someone else's AI before it appears under the app's name |
| Review notes stay inside DevPath | No outward posting | Loses the feature of comments on the PR |

**Recommendation at the time:** the assumed option.

**Decided: the assumed option.** An approved review note is posted to the GitHub PR by DevPath as the GitHub App, after a person approves it.

### (g) `ai_run` and the proposal record

`ai_run` stored provider, model, tokens and latency for calls DevPath no longer makes, so it is removed. Proposal `source` is set by the decision.

| Option | For | Against |
| --- | --- | --- |
| `source` only | The minimum | Cannot tell which rule, scenario or client produced a proposal |
| `source` plus `source_ref` (rule id, scenario id, or MCP client name) and `submitted_by` | Auditing, rate limiting per user, and "why was this suggested" | Two more columns |

**Recommendation at the time:** `source` plus `source_ref` and `submitted_by`.

**Decided: the recommendation.** `source_ref` holds the rule id, scenario id, or the MCP client name (the token id when a client name is not known); never a token secret or hash.

## Sources

Read from search results on 2026-12-18; not yet checked against the full pages.

1. MCP Java SDK documentation: <https://java.sdk.modelcontextprotocol.io/latest-snapshot/>
2. Spring AI reference, MCP overview and Streamable HTTP server: <https://docs.spring.io/spring-ai/reference/2.1/api/mcp/mcp-overview.html>
3. MCP authorization specification, 2026-07-28: <https://modelcontextprotocol.io/specification/2026-07-28/basic/authorization>
