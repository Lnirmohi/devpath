#!/usr/bin/env bash
# Tests the quality harness itself: the gated-path list in .github/workflows/gate.yml and scripts/verify.sh.
# Runs in Git Bash and in CI (ci.yml job "harness"). Exit 0 when every check passes.
set -u
cd "$(git rev-parse --show-toplevel)" || exit 1
fails=0
ok() { echo "ok    $1"; }
bad() { echo "FAIL  $1"; fails=$((fails + 1)); }

# --- 1. The gated-path regex, taken straight from gate.yml so the test cannot drift from it ---
eval "$(grep -E "^ +gated\+?=" .github/workflows/gate.yml | sed 's/^ *//')"
[ -n "${gated:-}" ] || { echo "FAIL  could not read the gated list from gate.yml"; exit 1; }

must_gate=(
  backend/src/main/resources/db/migration/V4__x.sql
  backend/src/main/java/dev/devpath/platform/security/SecurityConfiguration.java
  backend/src/main/java/dev/devpath/identity/web/AuthController.java
  backend/src/test/java/dev/devpath/identity/LoginIT.java
  backend/src/test/java/dev/devpath/platform/security/AnyTest.java
  backend/src/main/resources/application.yml
  backend/src/main/resources/application-dev.yml
  docs/api/openapi.json
  backend/build.gradle.kts
  backend/settings.gradle.kts
  settings.gradle.kts
  backend/gradle/wrapper/gradle-wrapper.properties
  frontend/package.json
  frontend/pnpm-lock.yaml
  CLAUDE.md
  .claude/settings.json
  .claude/agents/reviewer.md
  .github/workflows/ci.yml
  .github/workflows/gate.yml
  scripts/verify.sh
  scripts/test-harness.sh
)
must_not_gate=(
  README.md
  docs/design/login-and-sessions-hld.md
  docs/adr/0023-anything.md
  docs/security.md
  frontend/src/App.tsx
  frontend/src/api/schema.d.ts
  backend/src/main/java/dev/devpath/platform/outbox/OutboxProcessor.java
  backend/src/main/java/dev/devpath/platform/mail/EmailTemplates.java
  backend/src/test/java/dev/devpath/platform/mail/EmailTemplatesTest.java
  scripts/reset-test-containers.sh
  somewhere/CLAUDE.md.bak/notes.txt
)
for p in "${must_gate[@]}"; do
  if echo "$p" | grep -Eq "$gated"; then ok "gated: $p"; else bad "should be gated but is not: $p"; fi
done
for p in "${must_not_gate[@]}"; do
  if echo "$p" | grep -Eq "$gated"; then bad "should NOT be gated but is: $p"; else ok "not gated: $p"; fi
done

# --- 2. scripts/verify.sh ---
# Forced sides are echoed by the dry run.
out=$(VERIFY_SIDES="backend frontend" VERIFY_DRY_RUN=1 bash scripts/verify.sh 2>&1)
[ "$out" = "verify would check: backend frontend" ] && ok "dry run lists the forced sides" || bad "dry run output was: $out"

VERIFY_SIDES=bogus bash scripts/verify.sh >/dev/null 2>&1
[ $? -eq 2 ] && ok "an unknown side exits 2" || bad "an unknown side did not exit 2"

# Failure blocks (exit 2) up to the limit, then lets the stop through (exit 0). A fake pnpm that always fails
# stands in for a real failure, so this needs no Docker, Node or build.
shim=$(mktemp -d)
printf '#!/bin/sh\necho "AssertionError: forced failure"\nexit 1\n' >"$shim/pnpm"
chmod +x "$shim/pnpm"
mkdir -p .claude
saved=$(mktemp -d)
for f in .claude/.verify-pass-frontend .claude/.verify-blocked; do [ -f "$f" ] && mv "$f" "$saved/"; done
codes=""
for _ in 1 2 3; do
  PATH="$shim:$PATH" VERIFY_SIDES=frontend VERIFY_MAX_BLOCKS=2 bash scripts/verify.sh >"$shim/out" 2>&1
  codes="$codes $?"
done
[ "$codes" = " 2 2 0" ] && ok "a repeated failure blocks twice, then is let through (exit codes:$codes)" || bad "loop guard exit codes were:$codes (expected  2 2 0)"
grep -q "AssertionError" "$shim/out" || true
PATH="$shim:$PATH" VERIFY_SIDES=frontend VERIFY_MAX_BLOCKS=2 bash scripts/verify.sh >"$shim/out" 2>&1
grep -q "frontend-lint FAILED" "$shim/out" && ok "the summary names the failing step" || bad "summary did not name the failing step"
rm -f .claude/.verify-blocked .claude/.verify-pass-frontend
for f in "$saved"/.verify-*; do [ -f "$f" ] && mv "$f" .claude/; done
rm -rf "$shim" "$saved"

echo
if [ "$fails" -eq 0 ]; then echo "harness tests: all passed"; exit 0; fi
echo "harness tests: $fails failed"
exit 1
