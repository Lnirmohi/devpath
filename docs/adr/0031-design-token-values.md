# ADR-0031: Design token values

- **Status:** Accepted
- **Date:** 2026-12-24

## Context

ADR-0030 chose the monochrome direction and deferred some values to the token PR: the `accent` mapping, dark status fills and texture dots. The architect has now decided them. This ADR records them and amends the Accent row of ADR-0030.

## Decision

- **`accent` is the light wash.** Light: `zinc-100` with `accent-foreground` `zinc-900`. Dark: `zinc-800` with `accent-foreground` `zinc-50`. It is the hover and subtle-selected surface, as in shadcn/ui.
- **The near-black accent role of ADR-0030 is carried by `primary` and `ring`.** Primary buttons, the focus ring and strong emphasis use them (`zinc-950` light, `zinc-50` dark). This replaces the "Accent" row of ADR-0030; all other rows stand.
- **Dark status fills:** Done `zinc-600` (`#52525B`) with `zinc-50` text; Urgent `zinc-50` with `zinc-950` text.
- **Texture dots:** `zinc-300` (`#D4D4D8`) light, `zinc-700` (`#3F3F46`) dark.
- **Constraint for components:** the wash is only about 1.05:1 against the page in light mode and about 1.3:1 in dark mode, so a selected or active state must have a second cue besides the wash (weight, an indicator bar or a check). Chosen per component when the components are built.

## Deferred (not decided here)

- Button hover and disabled states and popover/dialog shadows. They are fixed when the components are built, and their tokens are added then.
- How dark mode is selected (`prefers-color-scheme` as in the current theme, or a `data-theme` attribute) and the CSS variable names. Decided in the theme PR. `design/tokens/tokens.css` is indicative only.
- How the fonts are loaded (see ADR-0030).

## Options considered

| Option | For | Against |
| --- | --- | --- |
| `accent` as light wash (chosen) | Matches shadcn/ui usage; keeps near-black for `primary` only | Low contrast on its own, so selection needs a second cue |
| `accent` as near-black | Matches the approved style guide | Duplicates `primary`; hover states would be heavy |

## Consequences

- `design/devpath.fig` and `design/tokens/` follow this ADR. The design file wins if they differ.
- The theme PR maps these tokens to the shadcn variables and must keep the second-cue rule.
