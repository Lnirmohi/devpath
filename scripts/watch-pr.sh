#!/usr/bin/env bash
# Waits for a PR's checks to finish, then prints one status line (see pr-status.sh). Replaces polling loops.
#   scripts/watch-pr.sh 20
# The wait itself prints nothing; it ends when every check has finished, or after about 9 minutes.
set -u
[ $# -eq 1 ] || { echo "usage: scripts/watch-pr.sh <pr-number>" >&2; exit 2; }
timeout 540 gh pr checks "$1" --watch --interval 20 >/dev/null 2>&1
exec "$(dirname "$0")/pr-status.sh" "$1"
