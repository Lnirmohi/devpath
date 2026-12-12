#!/usr/bin/env bash
# One compact line per pull request, so nobody has to read raw `gh` output.
#   scripts/pr-status.sh            your open PRs
#   scripts/pr-status.sh 17 18      those PRs (open or merged)
# Output: #N [branch] STATE merge=<GitHub merge state> labels=.. automerge=true|false checks: ok= fail= pending=
# Check results come from `.conclusion // .state // .status`. A run in progress reports conclusion "" (not null, so
# the fallback does not apply), which is why "" is counted as pending. SKIPPED and NEUTRAL are counted in none.
# merge=BEHIND means the branch is behind main (`gh pr update-branch N`); BLOCKED usually means checks are pending.
# shellcheck source=lib/clean.sh
set -u
set -f # no filename globbing of the argument list
. "$(dirname "$0")/lib/clean.sh"
if [ $# -eq 0 ]; then
  nums=$(gh pr list --author @me --state open --json number --jq '.[].number' 2>/dev/null)
else
  nums="$*"
fi
if [ -z "$nums" ]; then
  echo "no open PRs"
  exit 0
fi
for n in $nums; do
  case "$n" in
    '' | *[!0-9]*) echo "#$n: not a PR number"; continue ;;
  esac
  gh pr view "$n" --json number,headRefName,state,mergeStateStatus,labels,autoMergeRequest,statusCheckRollup,mergedBy --jq '
    [.statusCheckRollup[] | (.conclusion // .state // .status)] as $c
    | "#\(.number) [\(.headRefName)] \(.state)"
      + (if .state == "MERGED" then " by \(.mergedBy.login)" else " merge=\(.mergeStateStatus)" end)
      + " labels=[\([.labels[].name] | join(","))] automerge=\(.autoMergeRequest != null)"
      + " checks: ok=\([$c[] | select(. == "SUCCESS")] | length)"
      + " fail=\([$c[] | select(. == "FAILURE" or . == "ERROR" or . == "CANCELLED")] | length)"
      + " pending=\([$c[] | select(. == "" or . == "PENDING" or . == "IN_PROGRESS" or . == "QUEUED")] | length)"' 2>/dev/null \
    || echo "#$n: could not read (no such PR, or a gh error)"
done | clean # branch and label names come from GitHub
