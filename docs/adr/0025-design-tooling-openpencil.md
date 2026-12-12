# ADR-0025: Design tooling: OpenPencil for the design system

- **Status:** Accepted
- **Date:** 2026-12-12

## Context

The frontend has only a few colour and radius tokens and no recorded design direction. Tokens and components need one source of truth that both the architect and agents can work from, so screens stay consistent.

## Decision

- [OpenPencil](https://github.com/open-pencil/open-pencil) (MIT) is the design tool for DevPath's design system: colour, typography, spacing, radius and motion tokens, and reusable components.
- It is used two ways: the desktop app by the architect, and its local MCP server by agents. The MCP server (`@open-pencil/mcp`) is installed at user scope with `claude mcp add --scope user`, so nothing is added to the repository's `.mcp.json`.
- The design source file lives in the repository under `design/`.
- Google Stitch is optional, for exploring visual directions only. It is not set up. Using it needs a separate approval, because it needs a Google API key.

**Workflow**

1. Explore directions (optionally in Stitch).
2. The architect picks the direction and records it in its own ADR: palette, type scale, density, light and dark modes.
3. Tokens are built in OpenPencil in layers: primitives first, then semantic tokens that use shadcn/ui's names (`primary`, `muted`, `destructive` and so on), then type scale, spacing and radius.
4. Tokens reach code as CSS custom properties in the shadcn theme, `frontend/src/styles/index.css`. Agents theme the existing shadcn components. They do not replace them with components exported from OpenPencil.

## Options considered

| Option | For | Against |
| --- | --- | --- |
| OpenPencil for tokens and components, shadcn components themed from it (chosen) | One source of truth that agents can read through MCP; keeps accessible shadcn/Radix components (ADR-0004) | A new tool to learn; the design file must be kept in step with the theme CSS |
| Components exported from OpenPencil into code | Design and code match by construction | Replaces the shadcn components that ADR-0004 chose |
| Stitch as the design source | Fast visual exploration | Needs a Google API key; not a source of truth for tokens. Allowed for exploration only |

## Consequences

- The design file (`design/**`) and the theme file (`frontend/src/styles/index.css`) are architect decisions. This ADR extends the gated list in [ADR-0022](0022-path-gating-and-auto-merge.md) with those two paths, in `gate.yml`. The theme file is gated as a whole, so any PR that touches it, even a bug fix, waits for the architect.
- `CLAUDE.md` tells agents never to hard-code colours, spacing or type, and to use the theme's CSS variables.
- No design file or token changes are made by this ADR. The direction ADR and the first token PR come next.
- The MCP server is per user, so each machine that wants agent access must install it.
