#!/usr/bin/env bash
# Before opening a PR: size, whether the gate will label it, and whether the branch is current. One screen.
#   scripts/pr-preflight.sh                    uses origin/main as the base
#   scripts/pr-preflight.sh /path/to/pr.diff   also saves `git diff origin/main...HEAD` there (for the reviewer)
# The gated-path list is read from the gate workflow on origin/main, so this shows what the real gate will do.
set -u
cd "$(git rev-parse --show-toplevel)" || exit 1
git fetch -q origin main 2>/dev/null
base=origin/main
branch=$(git branch --show-current)

[ -n "${1:-}" ] && git diff "$base...HEAD" >"$1"

# Paths that were added or changed, plus the old path of deleted or renamed files.
changed=$(git diff --name-status -M "$base...HEAD" | awk -F'\t' '{ for (i = 2; i <= NF; i++) print $i }')
removed=$(git diff --name-status -M "$base...HEAD" | awk -F'\t' '$1 == "D" { print $2 } $1 ~ /^R/ { print $2 }')
files=$(echo "$changed" | grep -c .)

# Lines that count toward the ~400 guideline: everything except docs, tests and generated files.
lines=$(git diff --numstat "$base...HEAD" | awk '
  $3 ~ /^(docs\/|README\.md)/ || $3 ~ /(src\/test\/|\.test\.|\.spec\.|schema\.d\.ts$|openapi\.json$)/ { next }
  $1 != "-" { n += $1 + $2 } END { print n + 0 }')
all=$(git diff --shortstat "$base...HEAD" | sed 's/^ *//')

# The gate's own patterns, taken from the workflow as it is on main.
# MSYS_NO_PATHCONV stops Git Bash from rewriting "origin/main:path" as a Windows path list.
gate=$(MSYS_NO_PATHCONV=1 git show "$base:.github/workflows/gate.yml" 2>/dev/null)
gated=""; tests=""
if [ -n "$gate" ]; then
  eval "$(echo "$gate" | grep -E '^ +gated\+?=' | sed 's/^ *//')"
  eval "$(echo "$gate" | grep -E '^ +tests=' | sed 's/^ *//')"
fi
reasons=""
if [ -z "$gated" ]; then
  reasons="could not read the gate from origin/main"
else
  hit=$(echo "$changed" | grep -E "$gated" | head -3 | tr '\n' ' ')
  [ -n "$hit" ] && reasons="gated path(s): $hit"
  echo "$removed" | grep -Eq "$tests" 2>/dev/null && reasons="${reasons:+$reasons; }deletes or moves a test file"
fi
[ "$files" -eq 0 ] && reasons="no changes against $base"

echo "branch: $branch | $files file(s) | $all"
echo "counted lines (no docs/tests/generated): $lines of ~400 guideline$([ "$lines" -gt 400 ] && echo '  <-- over; explain or split')"
echo "behind $base: $(git rev-list --count HEAD..$base) | ahead: $(git rev-list --count $base..HEAD)"
if [ -n "$reasons" ]; then echo "gate: needs-architect ($reasons)"; else echo "gate: eligible for auto-merge"; fi
sides=$(VERIFY_DRY_RUN=1 bash scripts/verify.sh 2>/dev/null | sed 's/^verify would check: //')
echo "verify.sh would check: ${sides:-nothing}"
echo "title format: TAG - feature name (BE, FE, DOCS, PROC)"
