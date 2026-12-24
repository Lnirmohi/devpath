# ADR-0030: Visual direction: monochrome, hairline borders

- **Status:** Accepted (Accent row amended by ADR-0031)
- **Date:** 2026-12-19

## Context

[ADR-0025](0025-design-tooling-openpencil.md) calls for a recorded design direction before tokens are built. Directions were explored in Google Stitch (three from the playbook, plus the architect's own explorations). ADR-0025 said Stitch needed a separate approval; the architect directed its use for this exploration, from 2026-12-12, through its MCP server. The architect chose the monochrome board with hairline borders. The decisions below were taken while reviewing it and the style guide and components pages built from it. Values that were not decided one by one come from the style guide (Stitch screen `ae2a022d6aa146548144135cbe5ecf73`) and the components page (`b4974772fe0641ff8492a58d262c9a09`), both approved by the architect on 2026-12-19. The working log is `docs/design/stitch-log.md`.

## Decision

Monochrome with hairline borders keeps the work, not the interface, the hero. Near-black is the single accent, so colour appears only to signal an error. The flat, calm look suits long sessions. Signature details: monospace ticket keys, and a dashed "Proposed" outline that makes AI suggestions visibly unapproved. Trade-offs: control borders are stronger than the hairline to meet WCAG AA, and texture is limited to page backgrounds so text never sits on it.

**Foundation values (light / dark)**

| Foundation | Value |
| --- | --- |
| Neutrals | Cool zinc scale: 50 `#FAFAFA`, 100 `#F4F4F5`, 200 `#E4E4E7`, 300 `#D4D4D8`, 400 `#A1A1AA`, 500 `#71717A`, 600 `#52525B`, 700 `#3F3F46`, 800 `#27272A`, 900 `#18181B`, 950 `#111111` |
| Surfaces | Page `#FAFAFA` / `#111111`; card `#FFFFFF` / `#18181B`; wash `#F4F4F5` / `#27272A` |
| Accent | Near-black `#111111` / off-white `#FAFAFA`: primary buttons, active navigation, selected states, focus ring. No second accent |
| Text | Ink `#111111` / `#FAFAFA`; muted `#52525B` / `#A1A1AA` |
| Status | Monochrome. Light: Urgent black fill, High grey outline, Medium and Low plain grey, Done dark grey fill. Dark: Urgent off-white fill, High grey outline, Medium and Low plain grey, Done mid-grey fill |
| Error and destructive | One red: `#B91C1C` / `#F87171`. No green, amber or blue |
| Borders | Hairline 1 px `#E4E4E7` / `#27272A` on cards, tables, dividers. Control border `#71717A` in both modes on inputs, selects, checkboxes, outline buttons (WCAG 1.4.11): 4.8:1 on white, 4.6:1 on `#FAFAFA`, 3.9:1 on `#111111`, 3.7:1 on the dark card `#18181B`, 3.1:1 on the dark wash `#27272A` (do not use a lighter surface under a dark control) |
| Typography | Plus Jakarta Sans for all UI text; JetBrains Mono only for ticket keys, branch names and commit hashes. Sizes 12, 13, 14 (body), 16, 18, 22, 28, 36 px; weights 400 to 700. Sentence case, 12 px minimum, no uppercase letter-spaced labels |
| Spacing | 4 px base: 4, 8, 12, 16, 24, 32, 48, 64 |
| Radius | Pill for main (primary, secondary) buttons; 6 px inputs, selects, checkboxes, small tags; 8 px cards and dialogs; circles for avatars. A secondary button is a filled wash pill with no border; an outline button is a pill with the control border |
| Elevation | Borders first; shadows only on popovers, dropdowns and dialogs |
| Texture | Faint dot-matrix on the page background only, plus login and empty-state screens; never on cards, tables or behind text |
| Focus | 2 px ring in the accent, 2 px offset (18:1 against the page in both modes), clearly visible in dark mode. Links are underlined |
| Icons | Lucide, 16 px, 1.5 px stroke |
| Motion | 120 ms hovers, 200 ms panels, ease-out; respect reduced motion |
| Density | Rows 36 to 40 px; buttons 32 px small, 36 px default |
| Layout | Sidebar 240 px (collapsible), top bar 48 px, content max width 1280 px, 16 px column gutters |
| Avatars | Initials in a circle, no photos |
| AI-proposed items | Dashed 1 px outline and a small "Proposed" label until a person approves, with approve, edit and reject per item |

## Options considered

| Option | For | Against |
| --- | --- | --- |
| Calm workbench (cool greys, indigo accent) | Familiar, maps onto shadcn/ui defaults | Can feel generic; needs a signature detail |
| Warm mentor (stone, teal, rounded) | Friendly | Pink-tinted greys; encouraging copy risks reading as gamified |
| Terminal precision (near-black, amber, mono-led) | Distinct, data-first | Tiring over long sessions; mono everywhere hurts readability |
| Monochrome with hairline borders (chosen) | Work is the hero; one accent; calm; AI-proposed state stands out without a new colour | No colour to signal status, so every status needs a clear label; needs a stronger control border for AA |

The architect's own explorations are listed in the log.

## Consequences

- Tokens are built in OpenPencil from this table, then reach the shadcn theme (`frontend/src/styles/index.css`) as CSS custom properties, per ADR-0025. Both are architect-gated paths.
- Status and priority must always carry a text label, never colour alone. Error and destructive actions are the only red.
- Hairlines are decoration, not boundaries for controls: every input, select, checkbox and outline button uses the control border.
- The Stitch frames and `docs/design/stitch-log.md` are references; the design file under `design/` is the source of truth once it exists.
- Not decided here: the remaining dark-mode values (dark status fills with their contrast, texture dots, button hover and disabled states). They are fixed, and checked screen by screen, in the token PR.
- Plus Jakarta Sans and JetBrains Mono are new font dependencies. The theme PR must record how they are loaded, and needs an ADR if that adds an npm package that is not in the spec's stack table.
