#!/bin/sh
# Usage: migrations-changed.sh <old-commit> <new-commit>
# Resets reused test containers when the database migrations differ between the two commits.
# A hook must never block git, so this always exits 0.
old="$1"
new="$2"
case "$old" in ''|0000000000000000000000000000000000000000) exit 0 ;; esac
if [ -n "$(git diff --name-only "$old" "$new" -- backend/src/main/resources/db/migration 2>/dev/null)" ]; then
  "$(git rev-parse --show-toplevel)/scripts/reset-test-containers.sh"
fi
exit 0
