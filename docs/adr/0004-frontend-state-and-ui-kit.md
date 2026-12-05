# ADR-0004: Frontend state and UI kit

- **Status:** Accepted
- **Date:** 2026-12-05

## Context

The frontend needs a state approach and a component base that meets the accessibility bar.

## Decision

- React Query for server state; Zustand for local UI state.
- shadcn/ui with Tailwind CSS. Design tokens are CSS variables with light and dark themes.

## Options considered

| Option | For | Against |
| --- | --- | --- |
| React Query and Zustand (chosen) / React Query and Context | Spec default; avoids re-render problems | One more library |
| shadcn/ui and Tailwind (chosen) / Radix with CSS Modules | Faster; accessible Radix primitives | Adds Tailwind; component source lives in the repository |

## Consequences

The companion packages shadcn/ui requires are approved. Copied components are maintained as our own code.
