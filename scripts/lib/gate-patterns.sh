# Sourced by scripts/pr-preflight.sh and scripts/test-harness.sh.
#
# read_gate_patterns "<text of .github/workflows/gate.yml>" sets two variables: `gated` (paths that need the
# architect) and `tests` (test-file paths). The lines of the workflow that define them are PARSED with sed, never
# executed: no eval, so a hostile or broken line in the workflow cannot run commands here.
# The workflow keeps each pattern in a single-quoted assignment (gated='...', gated+='...', tests='...').
read_gate_patterns() {
  gated=$(printf '%s\n' "$1" | sed -n -e "s/^ *gated='\(.*\)'\$/\1/p" -e "s/^ *gated+='\(.*\)'\$/\1/p" | tr -d '\n')
  tests=$(printf '%s\n' "$1" | sed -n "s/^ *tests='\(.*\)'\$/\1/p" | head -n 1)
}
