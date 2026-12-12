#!/usr/bin/env bash
# Waits for a PR's checks to finish, then prints one status line (see pr-status.sh). Replaces polling loops.
#   scripts/watch-pr.sh 20
# It prints nothing while waiting. It first waits up to 60 seconds for the first check to appear (a PR that was
# just opened or pushed has none yet), then up to about 9 minutes for the checks to finish. A shell tool that
# calls it needs a timeout of at least 10 minutes.
set -u
[ $# -eq 1 ] || { echo "usage: scripts/watch-pr.sh <pr-number>" >&2; exit 2; }
case "$1" in '' | *[!0-9]*) echo "not a PR number: $1" >&2; exit 2 ;; esac
for _ in 1 2 3 4 5 6; do
  [ "$(gh pr checks "$1" --json name --jq length 2>/dev/null || echo 0)" -gt 0 ] && break
  sleep 10
done
timeout 540 gh pr checks "$1" --watch --interval 20 >/dev/null 2>&1
exec bash "$(dirname "$0")/pr-status.sh" "$1"
