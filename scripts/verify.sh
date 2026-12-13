#!/usr/bin/env bash
# Verifies the side(s) of the repo that changed: backend (./gradlew check) and/or frontend
# (lint, type check, format check, unit tests). Runs in Git Bash on Windows.
#
# Used as a Claude Code Stop hook (exit 2 blocks "done" and sends stderr back to Claude) and by hand.
# Exit 0: nothing to verify, or everything passed. Exit 2: something failed; stderr has a short summary.
# VERIFY_SIDES="backend frontend" overrides change detection. VERIFY_DRY_RUN=1 only prints the sides it would check.
# VERIFY_MAX_BLOCKS overrides the block limit (default 3).
#
# Three guards keep it from being a nuisance:
#  - A side that already passed for exactly the same changes is skipped.
#  - The same failure on identical changes blocks at most VERIFY_MAX_BLOCKS (default 3) times in a row. If the agent keeps changing files
#    and still fails, each new attempt counts as a fresh failure and keeps blocking, which is intended.
#  - If the hook is killed by its timeout nothing is recorded, so the next stop runs the whole check again.
set -u
cd "$(git rev-parse --show-toplevel)" || exit 0
mkdir -p .claude
MAX_BLOCKS=${VERIFY_MAX_BLOCKS:-3}

# Always first, and cheap: scripts, hooks and workflows must not contain stray control or non-ASCII bytes.
# shellcheck source=lib/stray-bytes.sh
. "$(git rev-parse --show-toplevel)/scripts/lib/stray-bytes.sh"
# shellcheck disable=SC2046
stray=""
[ -z "${VERIFY_DRY_RUN:-}" ] && stray=$(stray_in_files $(stray_scan_set))
if [ -n "$stray" ]; then
  # Counted like every other failure: it blocks at most MAX_BLOCKS times for the same bytes, then lets the stop through.
  sstate=$(printf '%s' "$stray" | sha1sum | cut -d' ' -f1)
  sprev=$(cut -d' ' -f1 .claude/.verify-stray 2>/dev/null)
  scount=$(cut -d' ' -f2 .claude/.verify-stray 2>/dev/null)
  case "$scount" in '' | *[!0-9]*) scount=0 ;; esac
  if [ "$sprev" = "$sstate" ]; then scount=$((scount + 1)); else scount=1; fi
  echo "verify: stray control or non-ASCII bytes in scripts, hooks or workflows (rewrite the file with the Write tool):" >&2
  printf '%s\n' "$stray" | head -5 | cut -c1-120 >&2
  if [ "$scount" -gt "$MAX_BLOCKS" ]; then
    rm -f .claude/.verify-stray
    printf '{"systemMessage":"verify: stray bytes still present after %s blocked attempts. Letting this stop through. This work is NOT verified."}\n' "$MAX_BLOCKS"
    exit 0
  fi
  echo "$sstate $scount" >.claude/.verify-stray
  exit 2
fi
rm -f .claude/.verify-stray

base=$(git merge-base HEAD origin/main 2>/dev/null || git merge-base HEAD main 2>/dev/null) || base=""
if [ -z "$base" ]; then
  # Fail closed: without main to compare against, committed work would look like "nothing changed".
  echo "verify: cannot find main to compare against; checking both sides" >&2
  base=$(git rev-parse HEAD)
  [ -z "${VERIFY_SIDES:-}" ] && VERIFY_SIDES="backend frontend"
fi

paths_for() { # side -> pathspecs (docs/api holds the OpenAPI contract that a backend test checks)
  case "$1" in
    backend) echo "backend docs/api" ;;
    frontend) echo "frontend" ;;
  esac
}

fingerprint() { # side: hash of everything that differs from the base commit under that side's paths
  # shellcheck disable=SC2046
  { git diff "$base" -- $(paths_for "$1")
    git ls-files -z -o --exclude-standard -- $(paths_for "$1") | while IFS= read -r -d '' f; do git hash-object -- "$f"; done
  } | sha1sum | cut -d' ' -f1
}

changed_sides() {
  local changed
  # -z and quotepath=off: git otherwise quotes unusual file names (octal escapes inside double quotes),
  # which would not match the patterns below.
  changed=$({ git -c core.quotepath=off diff -z --name-only "$base" HEAD; git -c core.quotepath=off diff -z --name-only HEAD; git -c core.quotepath=off ls-files -z -o --exclude-standard; } | tr '\0' '\n' | sort -u)
  echo "$changed" | grep -qE '^(backend/|docs/api/)' && echo backend
  echo "$changed" | grep -q '^frontend/' && echo frontend
  return 0
}

if [ -n "${VERIFY_SIDES:-}" ]; then sides=$VERIFY_SIDES; else sides=$(changed_sides | tr '\n' ' '); fi
[ -z "${sides// /}" ] && exit 0
if [ -n "${VERIFY_DRY_RUN:-}" ]; then echo "verify would check: $(echo $sides)"; exit 0; fi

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
  case "$side" in
    backend | frontend) ;;
    *) echo "verify: unknown side '$side'" >&2; exit 2 ;;
  esac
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
case "$count" in '' | *[!0-9]*) count=0 ;; esac # a planted state file must not reach the arithmetic below
if [ "$prev" = "$state" ]; then count=$((count + 1)); else count=1; fi
echo "$state $count" >.claude/.verify-blocked
if [ "$count" -gt "$MAX_BLOCKS" ]; then
  rm -f .claude/.verify-blocked
  msg="verify: still failing after $MAX_BLOCKS blocked attempts ($failed). Letting this stop through. This work is NOT verified."
  echo "$msg" >&2
  # Exit 0 does not feed stderr back to the agent, so the warning is also sent as a hook system message.
  printf '{"systemMessage":"%s"}
' "$msg"
  exit 0
fi
echo "verify: blocked (attempt $count of $MAX_BLOCKS). Fix the failures above." >&2
exit 2
