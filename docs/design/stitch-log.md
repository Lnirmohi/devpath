# DevPath: Stitch design log

Final values are in [ADR-0030](../adr/0030-visual-direction-monochrome.md). Where this log and the ADR differ, the ADR wins; superseded entries below say so. Plan: [stitch-playbook.md](stitch-playbook.md). Stitch was used for designing and inspecting only; no generated code enters the codebase.

- **Stitch project:** DevPath, ID `2104498966602069836`

## Steps

| Step | Status |
| --- | --- |
| 1. Project and brief restated | Done |
| 2. Directions (project board) | Done. Three generated; the architect added more explorations and chose frame 00 |
| 3. Style guide | Done. v3 `ae2a022d6aa146548144135cbe5ecf73` approved 2026-12-19 (decision 20); v1 and v2 superseded |
| 4. Components page | Done. `b4974772fe0641ff8492a58d262c9a09` approved 2026-12-19 (decision 21) |
| 5. Key screens | Login generated in Stitch as a reference (`4a8bcc251c63404c986e33420b3d6058`, not yet reviewed). The rest move to OpenPencil (decision 22) |
| 6. States and dark mode | Moves to OpenPencil |
| 7. Audit | Moves to OpenPencil |

## Stitch frames

Canvas names set through the API on 2026-12-19. Go by these names and the screen IDs; canvas labels and screen titles differed before.

| Canvas name | Source screen ID | What it is |
| --- | --- | --- |
| 00 CHOSEN - black and white board | `acab46d0ce87431dac8acfde0c73a2b0` | The architect's chosen look (favourite) |
| 01 Warm grey board (not chosen) | `71e7bea5cdf74afc88e047b55b6a3bee` | Warm grey board Claude first mistook for the choice |
| 02 Style guide v2 (needs redo) | `4c7af739cc844942aa749f0b500c5026` | Built from 01; superseded by v3 |
| (style guide v3) | `ae2a022d6aa146548144135cbe5ecf73` | "DevPath Monochrome - Style Guide", locked |
| (components) | `b4974772fe0641ff8492a58d262c9a09` | "DevPath Monochrome - Components", locked |
| 03 Components - tall, medium; 04 Components 1 - Controls | `98053e66...`, `4e44e1e9...`, `c66a23cf...` | Built from the old style guide; superseded |
| Old style guide (hidden) | `13cb06d96f5145758fb8b37e93a0b273` | v1; superseded |
| Original three directions | `3af82520...` Calm workbench, `34a65c35...` Warm mentor, `ce87c123...` Terminal precision | Step 2 output |
| Explorations added by the architect | Split-Pane Workbench `f1700779...`, Command-First Bento `07be88fa...`, Swimlane Matrix `e405ff8b...`, Reference Redesign `e7b292b2...`, Editorial Broadsheet `e9f142e5...`, Command-Center HUD `9c151691...`, Stacked Swimlanes `f5a464b4...`, Top-Nav Slate `60e71147...`, Duotone Dither `eb6266b9...` | Relabelled "Explore - ..." so no two frames share a name |

Design systems in the project: "DevPath Monochrome" `assets/8892323723699231543` (matches frame 00 and the decisions below). Older: "DevPath" `assets/d28519e0c42e4aee9bc80edb10858530` (Inter, warm greys) and three from the first round. The project's own default theme is still the old indigo "DevPath Workbench".

## Decisions (architect)

Dates are 2026-12-13 for 1 to 6, 2026-12-18 for 7 to 10, 2026-12-19 for the rest. Decisions 1 to 14 were taken while the architect and Claude were looking at the wrong reference (decision 15); the ones that still stand are marked.

1. Near-black is the accent (primary buttons, focus ring). Links are underlined, never colour-only. The focus ring stays clearly visible in dark mode. *Stands.* (The part about orange and green status colours is superseded by 17.)
2. Remove the gradient behind the top bar; flat surfaces. *Stands.*
3. Keep the texture only on the page background behind content and on the login and empty-state screens; none on cards, tables or anywhere text sits. *Stands.*
4. Replace the dark hero card and the velocity card with a one-line sprint header above the board. *Stands.*
5. Sentence case, 12 px minimum, AA contrast. Ticket keys (DVP-38) stay monospace; they are the signature detail. *Stands.*
6. Priority shown on every card, Done cards included. *Stands.*
7. Avatars are initials in a circle, no photos. *Stands.*
8. Anything the AI proposed gets a dashed hairline outline and a small "Proposed" label until a person approves it, with approve, edit and reject per item. *Stands.*
9. Radius: 6 px controls, 8 px cards and dialogs. *Refined by 18.*
10. Monospace font JetBrains Mono for ticket keys, branch names and commit hashes. UI font Inter. *UI font superseded by 16.*
11. Control borders are stronger than the hairline to meet WCAG 1.4.11. *Values superseded: the final control border is `#71717A` in both modes (ADR-0030).*
12. One follow-up Stitch call to fix the first style guide. *Done; superseded by 20.*
13. Direction rationale, as the architect approved it: "Monochrome with hairline borders keeps the work, not the interface, as the hero. Near-black is the single accent, so colour appears only to signal status. The flat, calm look suits long sessions. Signature details: monospace ticket keys, and a dashed 'Proposed' outline that makes AI suggestions visibly unapproved. Trade-offs: control borders are stronger than the hairline to meet WCAG AA, and texture is limited to page backgrounds so text never sits on it." *The ADR amends "only to signal status" to "only to signal an error", per 17.*
14. Style guide v2 approved as the foundation. *Superseded by 20.*
15. Correction: the frame renamed "... - Selected" and favourited is canvas instance `cc120b90b8e04b83a122bb9c29bf3d8a`, source screen `acab46d0...`, not `71e7bea5...`, which Claude had built the style guide from. Decisions 1 to 14 were re-checked against the real frame.
16. UI font is Plus Jakarta Sans (as in frame 00), replacing Inter. JetBrains Mono stays for keys, branches and hashes.
17. Status is monochrome, as in frame 00: Urgent black fill, High grey outline, Medium and Low plain grey, Done dark grey fill. One red for errors and destructive actions only. No green, amber or blue. (Frame 00's code uses a near-black fill for Done; the locked style guide and components page use dark grey, which the ADR follows.)
18. Pill-shaped main (primary and secondary) buttons only; inputs, selects, checkboxes and small tags 6 px; cards and dialogs 8 px; avatars round.
19. Icon set is Lucide, 16 px, 1.5 px stroke, not Material Symbols. Stitch may still draw Material-style icons; correct in review.
20. Style guide v3 approved and locked as the foundation. Its blue checkbox and faint lavender tint are Stitch defaults, to be corrected where the components are rebuilt.
21. Components page approved and locked. Its blue checkbox and missing input states (focus, error, disabled, help text) are corrected where the login form is built.
22. Switch to OpenPencil. Stitch exploration stops after the login screen. Tokens, components and all later screens are built in OpenPencil per ADR-0025, with the design file under `design/`. Order: direction ADR, tokens, components, then screens (project board, ticket detail, AI proposal review, PRD editor, release page, states, dark mode), then the frontend theme PR.

## What frame 00's code contains (read once, values only)

- Plus Jakarta Sans for all text and headings (the serif in its screenshot was a font that failed to load). JetBrains Mono is declared but ticket keys are set in the sans.
- Cool zinc monochrome: page `#FAFAFA`, surface `#FFFFFF`, ink `#111111`, `#18181B`, muted `#52525B`, subtle `#71717A`, border `#E4E4E7`, wash `#F4F4F5`, `#D4D4D8`, `#A1A1AA`. No colour at all.
- 8 px cards, 6 px inputs, pill primary buttons; 240 px sidebar; 4-column board with hairline dividers.
- Dotted and ASCII textures are defined in its CSS but not applied.
- Conflicts with the decisions above, to fix when building: uppercase 11 px tags and labels, keys not in the monospace font, one photo avatar, the hero and velocity cards, Material Symbols icons, no red for errors.

## Lessons from using Stitch

- Generate calls time out on the client side but still create the screen, sometimes many minutes later. Do not resend; wait, refresh and relist.
- Stitch re-tints: its generated design-system colours include lavender surfaces (`#fbf8ff`, `#eeedf7`), and its checkboxes default to blue. The final values come from the ADR, not from Stitch output.

## Open questions

- Review the login screen (`4a8bcc25...`) as a layout reference, or skip it.
- The OpenPencil MCP server was installed but not connected at the time of writing (the desktop app was closed); reconnect before building tokens.

## Step 1: Stitch's restatement of the brief

- **Target users:** Developers aged 20-35, comfortable with GitHub, VS Code and terminal workflows, long sessions on 1280-1920 px laptops, prioritising speed, clarity and keyboard shortcuts over decoration.
- **Personality and tone:** Calm, focused, trustworthy, quietly encouraging; a professional engineering tool, not childish or gamified.
- **Tech stack and theming:** React and shadcn/ui (Radix, Tailwind, CSS variables); light and dark equally well; WCAG 2.2 AA contrast.
- **Layout and responsiveness:** Dense, information-rich screens that stay uncluttered; desktop first, functional tablet, read-only phone.
- **Visual and AI guardrails:** No surface gradients, glassmorphism, glow, stock illustrations, UI emoji or multiple accents; every AI teammate suggestion (PM, reviewer, mentor) needs explicit approval.
