# design/

The design source for DevPath (ADR-0025, ADR-0030). Changes here need the architect's approval.

- `devpath.fig`: the OpenPencil design file. Source of truth for tokens and components. Saved from the OpenPencil desktop app.
- `tokens/`: a readable text mirror of the tokens in the design file, for review and diffs.
  - `Primitives/`, `Theme/Light`, `Theme/Dark`, `Scale/`: W3C design token (DTCG) files, one per collection and mode. Import them into OpenPencil with the `import_design_tokens` tool, or from the app. Theme tokens alias the primitives.
  - `tokens.css`: the same tokens exported as CSS custom properties. The frontend theme (`frontend/src/styles/index.css`) is a separate, gated change and is not edited here.

When the design file changes, re-export and update `tokens/` in the same PR.
