# DevPath — Stitch Design Playbook

Dec 12, 2026 · @Mocha

> Starting points only. The chosen direction and the final values are in [ADR-0030](../adr/0030-visual-direction-monochrome.md); where this playbook differs (Calm workbench, Inter, indigo, the type scale), the ADR wins.

A working guide for designing DevPath's visual language in Google Stitch, then moving it into OpenPencil and the shadcn/ui theme.

## Project brief

Paste this as your first message in Stitch. It gives Stitch the product, the users and the constraints before you ask for any screen.

```markdown
Product: DevPath, a web app for developers. A project management workspace where self-taught and junior developers take a side project from idea to release through a professional team lifecycle: PRD, tickets, board, pull requests, releases. AI teammates (a PM, a code reviewer and a mentor) help along the way, and every AI suggestion must be approved by the user before it changes anything.

Users: developers aged 20-35, comfortable with tools like GitHub, VS Code and terminal apps. They work on laptops (1280-1920 px wide) for long sessions. They value speed, clarity and keyboard shortcuts over decoration.

Personality: calm, focused, trustworthy, quietly encouraging. A tool that feels professional, never childish or gamified.

Constraints:
- Built with React and shadcn/ui (Radix primitives, Tailwind CSS, CSS variables for theming).
- Must support light and dark mode equally well.
- WCAG 2.2 AA contrast for all text and interactive elements.
- Dense, information-rich screens (boards, tables, lists), but never cramped.
- Desktop first; tablet must work; phone is read-only for now.

Don't: use gradients on surfaces, glassmorphism, stock illustrations, emoji in the UI, or more than one accent colour.
```

## Approach

Decide the foundations before the screens. Screens generated without foundations each invent their own colours and spacing, and nothing ties them together.

1. **Brief.** Paste the project brief. Ask Stitch to restate it in its own words, and correct anything it gets wrong.
2. **Explore directions.** Generate the same screen (the project board) in three directions. Judge the feel, not the details.
3. **Pick one direction.** Write down why in one or two sentences. This becomes the direction ADR.
4. **Lock foundations.** Colour, typography, spacing, radius, elevation, motion, icons, density (next sections). Ask Stitch to produce a style guide page showing all of them.
5. **Core components.** Button, input, select, checkbox, badge, card, table row, dialog, toast, tabs, avatar, sidebar item. Every variant and state on one page.
6. **Key screens.** Login, project board, ticket detail, PRD editor, AI proposal review, release page. Build them only from the components in step 5.
7. **States.** Empty, loading, error, success for every screen (see the completeness checklist).
8. **Dark mode.** Generate every key screen in dark mode and fix anything that breaks.
9. **Export.** Take the result to OpenPencil (see Handoff).

Work one step per Stitch conversation thread where you can. Long threads drift: Stitch starts changing decisions you already locked.

## Directions

My recommendation is **Calm workbench**: it suits long working sessions, matches the developer tools your users already live in, and maps cleanly onto shadcn/ui's neutral-first theming. Explore all three anyway; seeing the alternatives makes the choice deliberate.

| Direction | Feel | Colour | Type | Density | Risk |
| --- | --- | --- | --- | --- | --- |
| **Calm workbench** (recommended) | Quiet, focused, professional | Cool neutral greys, one indigo or blue accent | Inter or Geist; monospace for keys and code | Medium-high | Can feel generic; needs one signature detail |
| **Warm mentor** | Friendly, encouraging, approachable | Warm neutrals (stone), teal or green accent | Rounded sans (e.g. Plus Jakarta Sans) | Medium | Can feel less serious to experienced developers |
| **Terminal precision** | Technical, sharp, data-first | Near-black and off-white, amber or lime accent | Monospace-led headings with a plain sans for body | High | Tiring over long sessions; harder for beginners |

**Signature detail for Calm workbench.** Pick one recognizable touch so it doesn't look like every other shadcn app, for example: ticket keys (DVP-42) always in monospace with a subtle tinted chip, or a distinct visual treatment for anything the AI proposed (a dashed outline plus a small "Proposed" label until approved). The second one doubles as a product feature, since approval is core to DevPath.

## Personality and UX principles

Generic AI-made interfaces look alike because every decision falls back to a default. Personality comes from making deliberate choices that come from DevPath's purpose, then repeating them consistently.

**Principles for DevPath**

1. **The work is the hero.** Tickets, PRDs and code get the space and contrast; the interface around them steps back. No decoration competes with content.
2. **Teach in the moment, never lecture.** Mentor guidance appears next to the action it explains, in one or two sentences, and can be dismissed. No tutorial modals, no walls of text.
3. **Human in charge, always visible.** Anything the AI proposed looks different until a person approves it. The user can always see who (or what) changed something, and undo it.
4. **Keyboard first.** Every frequent action has a shortcut, shown in tooltips and menus. A command palette (Ctrl+K) reaches everything.
5. **Calm, then clear.** Quiet by default; colour and motion appear only to signal something: status, a change, an error. If everything is highlighted, nothing is.
6. **Honest states.** Loading, empty, offline, conflict and error are designed screens with a next step, not afterthoughts.
7. **Real content, real voice.** Microcopy sounds like a helpful senior colleague: direct, specific, a little warm. "No tickets yet. Break your PRD into tasks to get started." not "Nothing to see here! 🚀"

**What reads as AI slop, and what to do instead**

| Slop pattern | Do instead |
| --- | --- |
| Purple-to-blue gradients, glowing blobs, glassmorphism | Flat surfaces; one accent colour used sparingly |
| Hero headline + three feature cards + CTA on every page | Product screens that show the actual work |
| Everything centred with huge padding | Left-aligned, grid-based layouts that use the space |
| Rounded-2xl everything, soft shadows on every card | One radius scale; borders for structure, shadows only for overlays |
| Emoji and sparkle icons as decoration | Icons only where they carry meaning, from one set |
| Vague copy ("Supercharge your workflow") | Specific copy ("Turn your PRD into 12 tickets in one review") |
| Fake-looking placeholder data ("Lorem ipsum", "John Doe") | Realistic DevPath data: DVP-42, "Add refresh token rotation", real-sounding names |
| Same component styled three different ways | One component, used the same way everywhere |
| Animation everywhere | Motion only for feedback and orientation, under 200 ms |

**Add to your Stitch brief:** "Avoid generic AI-generated aesthetics: no gradients, glow effects, glassmorphism, emoji, centred marketing layouts or vague copy. Every visual choice must serve a developer doing focused work. Use realistic DevPath data in every screen."

## Foundations to decide

Each row is one decision. The starting point is a sensible default for Calm workbench; change it if your chosen direction calls for something else.

| Foundation | What to decide | Starting point |
| --- | --- | --- |
| Colour: neutrals | One grey scale, 50 to 950, used for backgrounds, borders and text | Slate or zinc (cool grey) |
| Colour: accent | One brand colour for primary actions, focus rings, links | Indigo 600 in light, indigo 400 in dark |
| Colour: status | Success, warning, danger, info; each with a background tint and a text shade | Green, amber, red, blue |
| Colour: semantic tokens | Names the code uses, mapped to the scales above | shadcn names: background, foreground, card, muted, primary, secondary, accent, destructive, border, input, ring |
| Typography: families | One UI font, one monospace | Inter or Geist; JetBrains Mono or Geist Mono |
| Typography: scale | 6-7 sizes with line heights and weights | 12, 13, 14 (body), 16, 20, 24, 30 px; weights 400, 500, 600 |
| Spacing | A base unit and a scale | 4 px base: 4, 8, 12, 16, 24, 32, 48, 64 |
| Radius | Corner rounding for small and large elements | 6 px for controls, 8-10 px for cards and dialogs |
| Elevation | How surfaces sit above each other | Borders first; shadows only for popovers, dropdowns and dialogs |
| Motion | Durations and easing | 120 ms for hovers, 200 ms for panels, ease-out; respect reduced motion |
| Icons | Set, size and stroke | Lucide (shadcn default), 16 px in dense UI, 1.5-2 px stroke |
| Density | Row heights and padding | Table and list rows 36-40 px; buttons 32 px (small) and 36 px (default) |
| Layout | Shell and grid | Left sidebar 240 px (collapsible), top bar 48 px, content max width 1280 px for documents |
| Focus | Keyboard focus style | 2 px ring in the accent colour with a 2 px offset, visible on every interactive element |

Ask Stitch to put all of these on a single style guide page, in both light and dark mode, before generating more screens.

## Prompt sequence

Use these in order. Replace anything in angle brackets. One change per prompt gets more reliable results than several at once.

1. **Check understanding.** "Restate DevPath's users, personality and constraints in five bullets. Don't design anything yet."
2. **Explore.** "Design the project board screen three times, one per direction: \<Calm workbench / Warm mentor / Terminal precision> as described here: \<paste the Directions rows>. Same content in all three: a sidebar, a board with columns Backlog, In progress, In review, Done, and 8 realistic ticket cards with keys like DVP-42, titles, assignee avatars, priority and labels."
3. **Lock foundations.** "Use the \<chosen> direction. Create a style guide page showing: colour scales and semantic tokens, typography scale, spacing scale, radius, elevation, focus ring and icon style. Use these values: \<paste your Foundations table>. Show light and dark mode side by side."
4. **Components.** "Using only the style guide, create a components page: buttons (primary, secondary, outline, ghost, destructive; sizes small and default; states default, hover, focus, disabled, loading), text input, textarea, select, checkbox, switch, badge, ticket card, table row, tabs, dialog, toast, avatar, sidebar item."
5. **Screens, one per prompt.** "Using only the existing components, design the \<ticket detail> screen." Then: login, PRD editor, AI proposal review, release page.
6. **States.** "Show the \<project board> in these states: empty (new project), loading (skeletons), error (failed to load), and with 200 tickets."
7. **Dark mode.** "Show \<screen> in dark mode. Keep the same tokens; don't invent new colours."
8. **Review.** "Audit all screens against the style guide. List every place that uses a colour, size or spacing value not in the style guide."

**When Stitch drifts.** Say: "Revert to the style guide. Only these tokens are allowed: \<list>." If it keeps drifting, start a new thread with the brief and the locked style guide.

## Vocabulary

Precise words get precise results. "Make it cleaner" leaves the meaning to Stitch; "increase whitespace between sections and reduce border contrast" doesn't.

| Term | Meaning | Use it like this |
| --- | --- | --- |
| Visual hierarchy | What the eye sees first, second, third | "The ticket title should lead the hierarchy; metadata is secondary." |
| Information density | How much fits on screen | "Increase density in the board; keep the PRD editor airy." |
| Whitespace / negative space | Empty space that separates groups | "Add more whitespace between sections, not inside cards." |
| Contrast | Difference in lightness between text and background | "Muted text must still meet 4.5:1 contrast." |
| Accent colour | The single colour for primary actions | "Use the accent only for primary buttons, links and focus." |
| Semantic token | A named role for a value (primary, muted, border) | "Use the muted token for secondary text, not a new grey." |
| Type scale | Fixed set of font sizes | "Stick to the type scale; no in-between sizes." |
| Weight | Font thickness (400, 500, 600) | "Use weight, not size, to separate labels from values." |
| Surface / layer | A background level (page, card, popover) | "Cards are one surface above the page; use a border, not a shadow." |
| Elevation | How high a surface sits (shadow depth) | "Only dialogs and dropdowns get elevation." |
| Affordance | A visual hint that something is interactive | "Ticket cards need a hover affordance." |
| Variant | A version of a component (primary, ghost) | "Add a ghost variant for toolbar buttons." |
| State | How a component looks in a situation (hover, focus, disabled, loading) | "Show every button state." |
| Empty state | A screen with no data yet | "Design an empty state that guides the first action." |
| Skeleton | Grey placeholder shapes while loading | "Use skeletons, not spinners, for the board." |
| Progressive disclosure | Show basics first, details on demand | "Hide advanced ticket fields behind 'More'." |
| Grid / alignment | Consistent columns and edges | "Align all content to an 8 px grid." |
| Gutter | Space between columns | "Use 16 px gutters between board columns." |
| Truncation | Cutting long text with an ellipsis | "Truncate ticket titles at two lines." |
| Microcopy | Short UI text (labels, hints, errors) | "Rewrite microcopy to be direct and friendly, no jargon." |

## Completeness checklist

A design feels complete when the unhappy paths are designed as carefully as the happy one. Tick these off before handing over.

**Foundations**

- [ ] Every colour on every screen comes from the style guide
- [ ] Text and controls meet WCAG AA contrast in light and dark mode
- [ ] Only type-scale sizes are used
- [ ] Spacing follows the scale; edges align to the grid

**States for every screen**

- [ ] Empty (first use, with a clear next action)
- [ ] Loading (skeletons matching the final layout)
- [ ] Error (what happened and what to do; retry where possible)
- [ ] Success feedback (toast or inline confirmation)
- [ ] Long and extreme content: long titles, 200 tickets, no avatar, very long names

**Interaction**

- [ ] Hover, focus, active and disabled for every interactive component
- [ ] Visible keyboard focus everywhere; logical tab order
- [ ] Destructive actions ask for confirmation
- [ ] Forms: labels, help text, inline validation errors, required markers

**DevPath-specific screens and moments**

- [ ] AI proposal review: proposed items look clearly different until approved; approve, edit, reject per item and in bulk
- [ ] Mentor guidance: an inline hint style that is helpful but dismissible, never a modal interruption
- [ ] Conflict (EditGuard): "someone else changed this" with a field-by-field merge view
- [ ] Live presence: "Ravi is editing" indicator on tickets
- [ ] Session expired and "new version available" banners (TabSafe, StaleTab)
- [ ] Offline: banner plus queued-changes indicator
- [ ] Active devices list with "sign out this device"
- [ ] Ticket keys, branch names and commit hashes in monospace

**Layout**

- [ ] Works at 1280, 1440 and 1920 px wide; sidebar collapses at tablet width
- [ ] Dark mode checked screen by screen, not assumed

## Handoff

Stitch is for exploring; OpenPencil and the repo hold the decisions. Bring back the decisions, not the generated code.

1. **Write the direction ADR.** Chosen direction, why, and the signature detail. Open it as a PR; it is gated for your review.
2. **Export from Stitch.** Screenshots of the style guide, the components page and each key screen in light and dark. If Stitch offers a DESIGN.md export, keep it too.
3. **Build tokens in OpenPencil.** Primitives first (grey scale, accent, status colours), then semantic tokens with shadcn's names, then type, spacing and radius. Light and dark as modes of the same collection.
4. **Rebuild core components in OpenPencil** from the tokens, using the Stitch components page as reference.
5. **Frontend session applies the theme.** It reads tokens through OpenPencil MCP and writes them as CSS variables in the shadcn theme. It restyles the existing shadcn components; it does not paste Stitch or OpenPencil generated code.
6. **Check in the browser.** Compare each built screen against its Stitch reference in light and dark mode, and file differences as tickets.
