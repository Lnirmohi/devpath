#!/usr/bin/env bash
# Verifies the side(s) of the repo that changed: backend (./gradlew check) and/or frontend
# (lint, type check, format check, unit tests). Runs in Git Bash on Windows.
#
# Used as a Claude Code Stop hook (exit 2 blocks "done" and sends stderr back to Claude) and by hand.
# Exit 0: nothing to verify, or everything passed. Exit 2: something failed; stderr has a short summary.
# VERIFY_SIDES="backend frontend" overrides change detection. VERIFY_DRY_RUN=1 only prints the sides it would check.
# VERIFY_MAX_BLOCKS overrides the block limit (default 3).
#
# Two guards keep it from being a nuisance:
#  - A side that already passed for exactly the same changes is skipped.
#  - The same failure blocks at most 3 times in a row, so an unfixable failure cannot loop forever.
set -u
cd "$(git rev-parse --show-toplevel)" || exit 0
mkdir -p .claude
MAX_BLOCKS=${VERIFY_MAX_BLOCKS:-3}

base=$(git merge-base HEAD origin/main 2>/dev/null || git merge-base HEAD main 2>/dev/null || git rev-parse HEAD)

paths_for() { # side -> pathspecs (docs/api holds the OpenAPI contract that a backend test checks)
  case "$1" in
    backend) echo "backend docs/api" ;;
    frontend) echo "frontend" ;;
  esac
}

fingerprint() { # side: hash of everything that differs from the base commit under that side's paths
  # shellcheck disable=SC2046
  { git diff "$base" -- $(paths_for "$1")
    git ls-files -o --exclude-standard -- $(paths_for "$1") | while read -r f; do git hash-object -- "$f"; done
  } | sha1sum | cut -d' ' -f1
}

changed_sides() {
  local changed
  changed=$({ git diff --name-only "$base" HEAD; git diff --name-only HEAD; git ls-files -o --exclude-standard; } | sort -u)
  echo "$changed" | grep -qE '^(backend/|docs/api/)' && echo backend
  echo "$changed" | grep -q '^frontend/' && echo frontend
  return 0
}

if [ -n "${VERIFY_SIDES:-}" ]; then sides=$VERIFY_SIDES; else sides=$(changed_sides | tr '\n' ' '); fi
[ -z "${sides// /}" ] && exit 0
if [ -n "${VERIFY_DRY_RUN:-}" ]; then echo "verify would check:$sides"; exit 0; fi

tmp=$(mktemp -d)
trap 'rm -rf "$tmp"' EXIT
failed=""

summarize() { # name logfile: the lines that explain the failure, not the whole log
  {
    echo "verify: $1 FAILED"
    grep -E "FAILED|tests completed|What went wrong|error:|error TS|violations|Expecting|AssertionError|Error:|problems? \(|✗|×" "$2" \
      | head -20 | cut -c1-200
    [ "${PIPESTATUS[0]}" -ne 0 ] && tail -n 15 "$2" | cut -c1-200
  } >&2
}

step() { # name dir command...
  local name=$1 dir=$2
  shift 2
  if (cd "$dir" && "$@") >"$tmp/$name.log" 2>&1; then return 0; fi
  failed="$failed $name"
  summarize "$name" "$tmp/$name.log"
}

for side in $sides; do
  fp=$(fingerprint "$side")
  if [ "$(cat ".claude/.verify-pass-$side" 2>/dev/null)" = "$fp" ]; then
    echo "verify: $side unchanged since it last passed, skipping." >&2
    continue
  fi
  before=$failed
  case "$side" in
    backend)
      if ! docker info >/dev/null 2>&1; then
        echo "verify: backend FAILED: Docker is not running, and the backend tests need it. Start Docker Desktop." >&2
        failed="$failed backend"
      else
        step backend backend ./gradlew check --console=plain
      fi ;;
    frontend)
      step frontend-lint frontend pnpm lint
      step frontend-types frontend pnpm exec tsc -b
      step frontend-format frontend pnpm format:check
      step frontend-tests frontend pnpm test ;;
    *) echo "verify: unknown side '$side'" >&2; exit 2 ;;
  esac
  [ "$failed" = "$before" ] && echo "$fp" >".claude/.verify-pass-$side"
done

if [ -z "$failed" ]; then
  rm -f .claude/.verify-blocked
  exit 0
fi

# Loop guard: count consecutive blocks for an identical set of changes.
state=$(printf '%s' "$sides $(for s in $sides; do fingerprint "$s"; done)" | sha1sum | cut -d' ' -f1)
prev=$(cut -d' ' -f1 .claude/.verify-blocked 2>/dev/null)
count=$(cut -d' ' -f2 .claude/.verify-blocked 2>/dev/null)
if [ "$prev" = "$state" ]; then count=$((count + 1)); else count=1; fi
echo "$state $count" >.claude/.verify-blocked
if [ "$count" -gt "$MAX_BLOCKS" ]; then
  rm -f .claude/.verify-blocked
  echo "verify: still failing after $MAX_BLOCKS blocked attempts ($failed). Letting this stop through; tell the user it is NOT verified." >&2
  exit 0
fi
echo "verify: blocked (attempt $count of $MAX_BLOCKS). Fix the failures above." >&2
exit 2
