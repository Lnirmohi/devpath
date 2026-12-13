#!/usr/bin/env bash
# Before opening a PR: size, whether the gate will label it, and whether the branch is current. One screen.
#   scripts/pr-preflight.sh                    uses origin/main as the base
#   scripts/pr-preflight.sh /path/to/pr.diff   also saves `git diff origin/main...HEAD` there (for the reviewer)
#   scripts/pr-preflight.sh --reviewed         run after the reviewer returns no BLOCKERs: records the diff it reviewed
# The last line says whether the reviewer has seen the current diff. A diff that changed since the last
# --reviewed run is STALE and the script exits 1: re-run the reviewer, then --reviewed again.
# The gated-path list is read from the gate workflow on origin/main, so this shows what the real gate will do.
set -u
# shellcheck source=lib/clean.sh
. "$(dirname "$0")/lib/clean.sh"
cd "$(git rev-parse --show-toplevel)" || exit 1
git fetch -q origin main 2>/dev/null || echo "WARNING: could not fetch origin/main; the numbers below use a stale copy"
base=origin/main
branch=$(git branch --show-current)
mkdir -p .claude
diff_hash=$(git diff "$base...HEAD" | sha1sum | cut -d' ' -f1)
if [ "${1:-}" = "--reviewed" ]; then
  echo "$branch $diff_hash" >.claude/.reviewed-diff
  echo "recorded: the reviewer has seen this diff of $branch"
  exit 0
fi

[ -n "${1:-}" ] && git diff "$base...HEAD" >"$1"

# Paths that were added or changed, plus the old path of deleted or renamed files.
changed=$(git -c core.quotepath=off diff --name-status -M "$base...HEAD" | awk -F'\t' '{ for (i = 2; i <= NF; i++) print $i }')
removed=$(git -c core.quotepath=off diff --name-status -M "$base...HEAD" | awk -F'\t' '$1 == "D" { print $2 } $1 ~ /^R/ { print $2 }')
files=$(echo "$changed" | grep -c .)

# The gate's own patterns, taken from the workflow as it is on origin/main (the gate runs from the base branch).
# They are parsed, not executed (see scripts/lib/gate-patterns.sh).
# shellcheck source=lib/gate-patterns.sh
. "$(dirname "$0")/lib/gate-patterns.sh"
# MSYS_NO_PATHCONV stops Git Bash from rewriting "origin/main:path" as a Windows path list.
gate=$(MSYS_NO_PATHCONV=1 git show "$base:.github/workflows/gate.yml" 2>/dev/null)
gated=""; tests=""
[ -n "$gate" ] && read_gate_patterns "$gate"

# Lines that count toward the ~400 guideline, as CLAUDE.md words it: everything except tests and generated files.
# Docs are NOT exempt.
skip="${tests:-@@none@@}|(^|/)schema\.d\.ts$|(^|/)openapi\.json$|(^|/)pnpm-lock\.yaml$"
lines=0
while IFS=$'\t' read -r add del path; do
  [ "$add" = "-" ] && continue
  printf '%s
' "$path" | grep -Eiq "$skip" && continue
  lines=$((lines + add + del))
done < <(git -c core.quotepath=off diff --numstat "$base...HEAD")
all=$(git diff --shortstat "$base...HEAD" | sed 's/^ *//')

reasons=""
if [ -z "$gated" ]; then
  reasons="could not read the gate from origin/main"
else
  hit=$(printf '%s
' "$changed" | grep -Ei "$gated" | head -3 | tr '\n' ' ')
  [ -n "$hit" ] && reasons="gated path(s): $hit"
  printf '%s
' "$removed" | grep -Eiq "$tests" 2>/dev/null && reasons="${reasons:+$reasons; }deletes or moves a test file"
fi
[ "$files" -eq 0 ] && reasons="no changes against $base"

recorded=$(cat .claude/.reviewed-diff 2>/dev/null)
review_ok=0
if [ "$recorded" = "$branch $diff_hash" ]; then review="up to date (it has seen this diff)"; review_ok=1
elif [ -z "$recorded" ]; then review="NEVER RUN on this diff: run the reviewer, then scripts/pr-preflight.sh --reviewed"
else review="STALE: the diff changed since the last review. Re-run the reviewer, then scripts/pr-preflight.sh --reviewed"; fi
[ "$files" -eq 0 ] && review_ok=1

{
echo "branch: $branch | $files file(s) | $all"
echo "counted lines (everything except tests and generated files): $lines of ~400 guideline$([ "$lines" -gt 400 ] && echo '  <-- over; explain or split')"
echo "behind $base: $(git rev-list --count HEAD..$base) | ahead: $(git rev-list --count $base..HEAD)"
if [ -n "$reasons" ]; then echo "gate by path: needs-architect ($reasons)"; else echo "gate by path: no gated paths (the real gate also checks author, fork, 3000+ files, hold and draft)"; fi
sides=$(VERIFY_DRY_RUN=1 bash scripts/verify.sh 2>/dev/null | sed 's/^verify would check: //')
echo "verify.sh would check: ${sides:-nothing}"
echo "title format: TAG - feature name (BE, FE, DOCS, PROC)"
echo "reviewer: $review"
} | clean
[ "$review_ok" = 1 ]
