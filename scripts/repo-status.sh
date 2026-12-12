#!/usr/bin/env bash
# The repository's harness state on one screen: main, required checks, strict, auto-merge, labels, recent CI and gate runs.
#   scripts/repo-status.sh
set -u
# shellcheck source=lib/clean.sh
. "$(dirname "$0")/lib/clean.sh"
repo=$(gh repo view --json nameWithOwner --jq .nameWithOwner 2>/dev/null) || { echo "gh is not signed in or this is not a GitHub repo" >&2; exit 1; }

# Everything printed passes through clean: commit subjects and branch names come from outside.
{
  echo "repo: $repo"
  gh api "repos/$repo/commits/main" --jq '"main: \(.sha[0:7]) \(.commit.message | split("\n")[0])"' 2>/dev/null
  gh api "repos/$repo/branches/main/protection/required_status_checks" \
    --jq '"required checks: \(.contexts | join(", ")) | strict (up to date before merge): \(.strict)"' 2>/dev/null \
    || echo "required checks: none readable (no classic branch protection?)"
  gh api "repos/$repo" --jq '"auto-merge allowed: \(.allow_auto_merge)"' 2>/dev/null
  labels=$(gh label list --json name --jq '.[].name' 2>/dev/null)
  for l in hold needs-architect; do
    echo "$labels" | grep -qx "$l" && echo "label $l: present" || echo "label $l: MISSING"
  done
  echo "CI on main (newest first):"
  gh run list --branch main --workflow ci.yml --limit 3 --json headSha,conclusion,status,event \
    --jq '.[] | "  \(.headSha[0:7]) \(.event) \(if .status == "completed" then .conclusion else .status end)"' 2>/dev/null
  echo "gate runs (newest first):"
  gh run list --workflow gate.yml --limit 3 --json headBranch,conclusion,status \
    --jq '.[] | "  \(.headBranch) \(if .status == "completed" then .conclusion else .status end)"' 2>/dev/null
} | clean
