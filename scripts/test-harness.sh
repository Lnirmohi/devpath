#!/usr/bin/env bash
# Tests the quality harness itself: the gated-path list and the gate logic in .github/workflows/gate.yml,
# and scripts/verify.sh. Runs in Git Bash and in CI (ci.yml job "harness"). Exit 0 when every check passes.
set -u
cd "$(git rev-parse --show-toplevel)" || exit 1
fails=0
ok() { echo "ok    $1"; }
bad() {
  echo "FAIL  $1"
  fails=$((fails + 1))
  # SHOW_GATE_OUT=1 prints what the gate script and the fake gh saw, to debug a failing scenario.
  if [ -n "${SHOW_GATE_OUT:-}" ] && [ -f "$work/gate.out" ]; then sed 's/^/      gate: /' "$work/gate.out"; sed 's/^/      gh:   /' "$work/gh.log"; fi
}

work=$(mktemp -d)
saved=$(mktemp -d)
mkdir -p .claude
# Put back any state files of the developer's own verify runs, even if this script is interrupted.
cleanup() {
  rm -f .claude/.verify-blocked .claude/.verify-stray .claude/.verify-pass-frontend scripts/zz-stray-sample.sh
  git rm -q --cached -f scripts/zz-stray-sample.sh 2>/dev/null
  for f in "$saved"/.verify-*; do [ -f "$f" ] && mv "$f" .claude/; done
  rm -rf "$work" "$saved"
}
trap cleanup EXIT
for f in .claude/.verify-pass-frontend .claude/.verify-blocked; do [ -f "$f" ] && mv "$f" "$saved/"; done

# --- 1. The gated-path regex, taken straight from gate.yml so the test cannot drift from it ---
. scripts/lib/gate-patterns.sh
read_gate_patterns "$(cat .github/workflows/gate.yml)"
[ -n "${tests:-}" ] || { echo "FAIL  could not read the test-file pattern from gate.yml"; exit 1; }
[ -n "${gated:-}" ] || { echo "FAIL  could not read the gated list from gate.yml"; exit 1; }

must_gate=(
  backend/src/main/resources/db/migration/V4__x.sql
  backend/src/main/java/dev/devpath/platform/security/SecurityConfiguration.java
  backend/src/main/java/dev/devpath/identity/web/AuthController.java
  backend/src/test/java/dev/devpath/identity/LoginIT.java
  backend/src/test/java/dev/devpath/platform/security/AnyTest.java
  backend/src/main/resources/application.yml
  backend/src/main/resources/application-dev.yml
  backend/src/main/resources/application-prod.properties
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
  .Claude/settings.json
  .GitHub/workflows/ci.yml
  Scripts/verify.sh
  claude.md
  .GITHOOKS/post-checkout
  DOCS/ADR/0099-x.md
  scripts/reset-test-containers.sh
  scripts/anything-new.sh
  .githooks/post-checkout
  Dockerfile
  backend/Dockerfile
  deploy/render/Dockerfile
  backend/gradlew
  backend/gradlew.bat
  backend/gradle.properties
  backend/src/test/resources/application-test.yml
  backend/src/test/resources/db/fixture.sql
  docs/adr/0023-anything.md
  docs/adr/template.md
  docs/spec.md
  frontend/src/auth/session.ts
  frontend/src/auth/pages/SignIn.tsx
  design/devpath.op
  design/tokens/colors.json
  Design/devpath.op
  frontend/src/styles/index.css
  .mcp.json
  frontend/.mcp.json
  frontend/.npmrc
  .npmrc
  frontend/.pnpmfile.cjs
  pnpm-workspace.yaml
  frontend/pnpm-workspace.yaml
  compose.yaml
  compose.override.yml
  docker-compose.yml
  buildSrc/src/main/kotlin/x.kt
  backend/buildSrc/build.gradle.kts
  backend/app/conventions.gradle.kts
  Compose.YAML
)
must_not_gate=(
  docs/compose-notes.md
  frontend/src/buildSrc.ts
  frontend/src/npmrc.ts
  docs/gradle.kts.md
  README.md
  docs/design/login-and-sessions-hld.md
  docs/security.md
  docs/spec.md.bak
  docs/specs/other.md
  docs/adr-notes.md
  frontend/src/App.tsx
  frontend/src/api/schema.d.ts
  backend/src/main/java/dev/devpath/platform/outbox/OutboxProcessor.java
  backend/src/main/java/dev/devpath/platform/mail/EmailTemplates.java
  backend/src/test/java/dev/devpath/platform/mail/EmailTemplatesTest.java
  somewhere/CLAUDE.md.bak/notes.txt
  frontend/src/authors/list.ts
  frontend/src/author.ts
  docs/Dockerfile.md
  backend/Dockerfile.md
  backend/gradlew.txt
  frontend/src/styles/index.css.bak
  frontend/src/styles/other.css
  mydesign/notes.md
  frontend/design/notes.md
)
for p in "${must_gate[@]}"; do
  if echo "$p" | grep -Eiq "$gated"; then ok "gated: $p"; else bad "should be gated but is not: $p"; fi
done
for p in "${must_not_gate[@]}"; do
  if echo "$p" | grep -Eiq "$gated"; then bad "should NOT be gated but is: $p"; else ok "not gated: $p"; fi
done

deleted_tests=(
  backend/src/test/java/dev/devpath/identity/LoginIT.java
  backend/src/test/java/dev/devpath/anything/FooTest.java
  frontend/src/app/App.test.tsx
  frontend/src/auth/session.spec.ts
  frontend/e2e/signup.spec.ts
  frontend/tests/helpers.ts
  frontend/src/__tests__/auth.ts
  frontend/src/auth/session.test.mts
  frontend/e2e/login.spec.cts
)
not_tests=(
  README.md
  backend/src/main/java/dev/devpath/identity/web/AuthController.java
  frontend/src/app/App.tsx
  docs/design/login-and-sessions-lld.md
  frontend/src/contest.ts
)
for p in "${deleted_tests[@]}"; do
  if echo "$p" | grep -Eiq "$tests"; then ok "test file: $p"; else bad "should count as a test file but does not: $p"; fi
done
for p in "${not_tests[@]}"; do
  if echo "$p" | grep -Eiq "$tests"; then bad "should NOT count as a test file but does: $p"; else ok "not a test file: $p"; fi
done

# --- 2. The gate script itself, run against a fake `gh` that records every call ---
# The script is the `run:` block of gate.yml with its 10-space indent removed.
awk 'f { sub(/^          /, ""); print } /^        run: \|$/ { f = 1 }' .github/workflows/gate.yml >"$work/gate-run.sh"
mkdir "$work/bin"
cat >"$work/bin/gh" <<'SH'
#!/bin/sh
echo "$*" >>"$GH_LOG"
case "$1" in
  api)
    [ "${FAKE_API_FAIL:-}" = 1 ] && exit 1
    # The call that lists removed and renamed paths has the word "removed" in its jq filter.
    case "$*" in
      *removed*) printf '%s\n' "${FAKE_REMOVED:-}" ;;
      *) printf '%s\n' "$FAKE_FILES" ;;
    esac
    exit 0 ;;
  pr)
    case "$2" in
      view)
        case "$*" in
          *changedFiles*) echo "${FAKE_CHANGED:-3}" ;;
          *autoMergeRequest*) printf '%s' "${FAKE_ARMED:-}" ;;
          *labels*) printf '%s
' "${FAKE_LABELS:-}" ;;
        esac
        exit 0 ;;
      merge) [ "${FAKE_DISABLE_FAILS:-}" = 1 ] && case "$*" in *--disable-auto*) exit 1 ;; esac
        exit 0 ;;
    esac ;;
esac
exit 0
SH
chmod +x "$work/bin/gh"

# run_gate <label> <files> [VAR=value ...]: runs the gate script; sets $code and $log.
run_gate() {
  local label=$1 files=$2
  shift 2
  : >"$work/gh.log"
  env PATH="$work/bin:$PATH" GH_LOG="$work/gh.log" GH_REPO=o/r PR=7 AUTHOR=owner OWNER=owner FROM_FORK=false \
    DRAFT=false FAKE_FILES="$files" "$@" bash --noprofile --norc -eo pipefail "${gate_script:-$work/gate-run.sh}" >"$work/gate.out" 2>&1
  code=$?
  log=$(cat "$work/gh.log")
  : "$label"
}
did() { echo "$log" | grep -qF -- "$1"; }
line_of() { echo "$log" | grep -nF -- "$1" | head -1 | cut -d: -f1; }

run_gate gated "backend/src/main/resources/db/migration/V9__x.sql"
if [ $code -eq 0 ] && did "pr edit 7 --add-label needs-architect" && ! did "--auto --squash"; then ok "gate: a gated PR is labeled and not auto-merged"; else bad "gate: gated PR handling (exit $code)"; fi
if [ "$(line_of "pr merge 7 --disable-auto")" -lt "$(line_of "pr edit 7 --add-label")" ] 2>/dev/null; then ok "gate: auto-merge is switched off before the label is added"; else bad "gate: auto-merge was not switched off before labeling"; fi

run_gate ungated "README.md"
if [ $code -eq 0 ] && did "pr merge 7 --auto --squash" && ! did "--add-label"; then ok "gate: an ungated PR gets auto-merge and no label"; else bad "gate: ungated PR handling (exit $code)"; fi

run_gate armed "backend/src/main/resources/db/migration/V9__x.sql" FAKE_ARMED=yes
[ $code -ne 0 ] && ok "gate: fails when auto-merge is still on after trying to disable it" || bad "gate: stayed green with auto-merge still on"

run_gate disable-fails "backend/src/main/resources/db/migration/V9__x.sql" FAKE_DISABLE_FAILS=1
[ $code -eq 0 ] && ok "gate: a failing disable call is fine when auto-merge is off" || bad "gate: failed although auto-merge was off"

run_gate api-down "README.md" FAKE_API_FAIL=1
if [ $code -ne 0 ] && did "--disable-auto" && ! did "--auto --squash"; then ok "gate: if the file list cannot be read it fails and switches auto-merge off"; else bad "gate: API failure handling (exit $code)"; fi

run_gate stranger "README.md" AUTHOR=mallory
if [ $code -eq 0 ] && did "--add-label needs-architect" && ! did "--auto --squash"; then ok "gate: a PR from another author is gated"; else bad "gate: other author not gated"; fi

run_gate fork "README.md" FROM_FORK=true
if [ $code -eq 0 ] && did "--add-label needs-architect" && ! did "--auto --squash"; then ok "gate: a PR from a fork is gated"; else bad "gate: fork not gated"; fi

run_gate huge "README.md" FAKE_CHANGED=3000
if [ $code -eq 0 ] && did "--add-label needs-architect" && ! did "--auto --squash"; then ok "gate: a PR with 3000 or more files is gated"; else bad "gate: huge PR not gated"; fi

run_gate draft "README.md" DRAFT=true
if [ $code -eq 0 ] && ! did "--auto --squash" && ! did "--add-label"; then ok "gate: a draft PR does not get auto-merge"; else bad "gate: draft handling"; fi

run_gate delete-test "README.md" FAKE_FILES=$'README.md
backend/src/test/java/dev/devpath/FooTest.java' FAKE_REMOVED="backend/src/test/java/dev/devpath/FooTest.java"
if [ $code -eq 0 ] && did "--add-label needs-architect" && ! did "--auto --squash"; then ok "gate: deleting a test file is gated"; else bad "gate: test deletion not gated"; fi

run_gate modify-test "backend/src/test/java/dev/devpath/anything/FooTest.java"
if [ $code -eq 0 ] && did "--auto --squash" && ! did "--add-label"; then ok "gate: changing a test file without removing it is not gated"; else bad "gate: modified test file wrongly gated"; fi

run_gate renamed-test "docs/x.txt" FAKE_REMOVED="backend/src/test/java/dev/devpath/anything/FooTest.java"
if [ $code -eq 0 ] && did "--add-label needs-architect" && ! did "--auto --squash"; then ok "gate: moving a test file away counts as deleting it"; else bad "gate: renamed-away test not gated"; fi

run_gate delete-other "README.md" FAKE_REMOVED="docs/old-notes.md"
if [ $code -eq 0 ] && did "--auto --squash"; then ok "gate: deleting a non-test file is not gated by itself"; else bad "gate: non-test deletion wrongly gated"; fi

run_gate hold "README.md" FAKE_LABELS="hold"
if [ $code -eq 0 ] && ! did "--auto --squash" && did "--disable-auto" && ! did "--remove-label" && ! did "--add-label"; then ok "gate: hold keeps auto-merge off and leaves every label alone"; else bad "gate: hold handling (exit $code)"; fi

run_gate hold-by-hand "README.md" FAKE_LABELS=$'hold
needs-architect'
if [ $code -eq 0 ] && ! did "--auto --squash" && ! did "--remove-label"; then ok "gate: a hand-added needs-architect label survives while on hold"; else bad "gate: hand-added label removed under hold"; fi

run_gate hold-case "README.md" FAKE_LABELS="Hold"
if [ $code -eq 0 ] && ! did "--auto --squash"; then ok "gate: the hold label matches in any letter case"; else bad "gate: Hold (capital H) was not honored"; fi

run_gate hold-armed "README.md" FAKE_LABELS="hold" FAKE_ARMED=yes
[ $code -ne 0 ] && ok "gate: hold fails if auto-merge cannot be switched off" || bad "gate: hold stayed green with auto-merge on"

run_gate hold-gated "backend/src/main/resources/db/migration/V9__x.sql" FAKE_LABELS="hold"
if [ $code -eq 0 ] && did "--add-label needs-architect" && ! did "--auto --squash"; then ok "gate: a gated PR on hold is still labeled"; else bad "gate: gated PR on hold"; fi

# The `removed` filter runs inside gh, which the fake cannot evaluate, so check it with jq where jq exists (CI has it).
filter=$(grep -E 'removed=\$\(gh api' .github/workflows/gate.yml | sed "s/.*--jq '\(.*\)')\$/\1/")
[ -n "$filter" ] || bad "gate: could not extract the removed-files jq filter from gate.yml"
if command -v jq >/dev/null 2>&1; then
  sample='[{"filename":"a.md","status":"modified"},{"filename":"gone.java","status":"removed"},{"filename":"new/place.txt","previous_filename":"old/FooTest.java","status":"renamed"},{"filename":"added.java","status":"added"}]'
  got=$(echo "$sample" | jq -r "$filter" | tr '
' ' ')
  [ "$got" = "gone.java old/FooTest.java " ] && ok "gate: the removed-files filter reports deletions and the old path of renames" || bad "gate: removed-files filter returned: $got"
else
  echo "skip  gate: removed-files filter (jq is not installed here; CI runs it)"
fi

# A broken path pattern makes grep exit with an error; the gate must fail and switch auto-merge off, not treat the PR as ungated.
sed "s/^gated='^(backend/gated='^((backend/" "$work/gate-run.sh" >"$work/gate-bad.sh"
gate_script="$work/gate-bad.sh" run_gate bad-pattern "README.md"
if [ $code -ne 0 ] && did "--disable-auto" && ! did "--auto --squash"; then ok "gate: a broken path pattern fails closed (auto-merge off, job fails)"; else bad "gate: broken pattern handling (exit $code)"; fi

# --- 3. Every script parses; the status utilities fail the way their documentation says ---
for f in scripts/*.sh .githooks/*; do
  bash -n "$f" 2>/dev/null && ok "parses: $f" || bad "syntax error in $f"
done
DEMO_ALLOW_LOCAL=1 DEMO_URL=http://127.0.0.1:9 bash scripts/demo-check.sh >"$work/demo.out" 2>&1
[ $? -eq 1 ] && grep -q "no answer within 40s" "$work/demo.out" && ok "demo-check: an unreachable demo exits 1 with one line" || bad "demo-check: unreachable case"
for u in 'https://user:pw@x.example' 'https://x.example/a?b=c' 'http://127.0.0.1' 'http://169.254.169.254/latest' 'http://localhost:8080' 'http://2130706433' 'https://x.example/%24'; do
  bash scripts/demo-check.sh "$u" >/dev/null 2>&1
  [ $? -eq 2 ] && ok "security: demo-check refuses $u" || bad "demo-check accepted $u"
done
env -u DEMO_URL bash scripts/demo-check.sh >/dev/null 2>&1
[ $? -eq 2 ] && ok "demo-check: no URL exits 2" || bad "demo-check: missing URL did not exit 2"

# --- 3b. Security regressions: no code from data, and hostile arguments are refused ---
# No script may run text as code. (Patterns are built from pieces so this file does not match itself.)
evalpat='(^|[[:space:];&|(])ev'"al"'[[:space:]]|(bash|sh)[[:space:]]+-c[[:space:]]|(source|\.)[[:space:]]+<\('
if grep -nE "$evalpat" scripts/*.sh scripts/lib/*.sh .githooks/* >"$work/eval.out" 2>&1; then
  bad "a script runs text as code: $(head -1 "$work/eval.out")"
else
  ok "security: no script runs text as code"
fi
# The workflows pass event data through env, never by pasting an expression into a run block. The scanner covers
# inline `run: ...`, the `- run:` step form and block scalars, and `script:` blocks. It is a tripwire, not a proof.
cat >"$work/scan.awk" <<'AWK'
function indent(s) { match(s, /^ */); return RLENGTH }
/^ *(- )?(run|script):/ {
  r = 0
  if ($0 ~ /\$\{\{/) print f ": " $0
  if ($0 ~ /(run|script): *[|>][-+]?[ ]*$/) { r = 1; ki = indent($0) + ($0 ~ /^ *- / ? 2 : 0) }
  next
}
r && $0 !~ /^ *$/ { if (indent($0) <= ki) { r = 0 } else if ($0 ~ /\$\{\{/) print f ": " $0 }
AWK
scan_workflow() { awk -v f="$1" -f "$work/scan.awk" "$1"; }
printf '%s\n' 'jobs:' '  a:' '    steps:' '      - run: echo "${{ github.event.pull_request.title }}"' \
  '      - name: b' '        run: echo "${{ github.head_ref }}"' '      - name: c' '        run: |' \
  '          echo ok' '          echo "${{ github.event.comment.body }}"' '      - name: d' '        env:' \
  '          SAFE: ${{ github.token }}' '        run: echo "$SAFE"' >"$work/bad.yml"
n_bad=$(scan_workflow "$work/bad.yml" | wc -l)
[ "$n_bad" -eq 3 ] && ok "security: the workflow scanner finds all three injection forms in a bad sample" || bad "workflow scanner found $n_bad of 3 injections in the bad sample"
inject=$(for f in .github/workflows/*.yml .github/workflows/*.yaml; do [ -f "$f" ] && scan_workflow "$f"; done)
[ -z "$inject" ] && ok "security: no workflow run block pastes a \${{ }} expression" || bad "workflow run block uses an expression: $inject"
# The gate's pattern lines are all single-quoted assignments, so none was silently skipped by the reader.
n_all=$(grep -cE "^ +gated\+?=" .github/workflows/gate.yml)
n_read=$(grep -cE "^ +gated\+?='.*'$" .github/workflows/gate.yml)
[ "$n_all" -eq "$n_read" ] && ok "security: every gated pattern line is read ($n_read of $n_all)" || bad "the pattern reader skipped a gated line ($n_read of $n_all)"
# No stray control or non-ASCII bytes in anything that runs: a script written through a layer that mangles escapes
# can end up with raw NUL or escape bytes. The one intentional exception is the failure markers in verify.sh.
. scripts/lib/stray-bytes.sh
# shellcheck disable=SC2046
stray=$(stray_in_files $(stray_scan_set))
[ -z "$stray" ] && ok "security: no stray control or non-ASCII bytes in scripts, hooks and workflows" || bad "stray bytes found: $(echo "$stray" | head -2 | cut -c1-80)"
# The scanner itself must catch bad bytes (ESC, NUL, non-ASCII) and pass clean text.
printf 'ok line\nbad \033[2J line\n' >"$work/esc.sh"
printf 'ok line\nnul \000 byte\n' >"$work/nul.sh"
printf 'ok line\ncaf\303\251\n' >"$work/utf.sh"
printf 'ok line\n\tindented\n' >"$work/clean.sh"
hits=$(stray_in_files "$work/esc.sh" "$work/nul.sh" "$work/utf.sh" | wc -l)
[ "$hits" -eq 3 ] && ok "stray-bytes: finds ESC, NUL and non-ASCII samples" || bad "stray-bytes found $hits of 3 bad samples"
[ -z "$(stray_in_files "$work/clean.sh")" ] && ok "stray-bytes: passes clean text" || bad "stray-bytes flagged clean text"
# verify.sh refuses (exit 2) when a script in the tree has a stray byte; the pre-commit hook refuses the same staged file.
printf '#!/bin/sh\necho \033[2J\n' >scripts/zz-stray-sample.sh
rm -f .claude/.verify-stray
VERIFY_MAX_BLOCKS=1 VERIFY_SIDES="" bash scripts/verify.sh >/dev/null 2>&1; vcode=$?
VERIFY_MAX_BLOCKS=1 VERIFY_SIDES="" bash scripts/verify.sh >/dev/null 2>&1; vcode2=$?
VERIFY_DRY_RUN=1 VERIFY_SIDES="backend" bash scripts/verify.sh >/dev/null 2>&1; dcode=$?
rm -f .claude/.verify-stray
git add -f scripts/zz-stray-sample.sh 2>/dev/null
sh .githooks/pre-commit >/dev/null 2>&1; pcode=$?
git rm -q --cached -f scripts/zz-stray-sample.sh 2>/dev/null; rm -f scripts/zz-stray-sample.sh
[ "$vcode" -eq 2 ] && ok "stray-bytes: verify.sh exits 2 on a stray byte" || bad "verify.sh exit was $vcode on a stray byte"
[ "$pcode" -eq 1 ] && ok "stray-bytes: pre-commit refuses a staged stray byte" || bad "pre-commit exit was $pcode on a stray byte"
[ "$vcode2" -eq 0 ] && ok "stray-bytes: the same stray byte is let through after the block limit" || bad "verify.sh second exit was $vcode2, expected 0"
[ "$dcode" -eq 0 ] && ok "stray-bytes: a dry run skips the scan" || bad "dry run exit was $dcode with a stray byte present"
marker=$(printf 'What went wrong \033\n' | stray_in_stdin other.sh)
exempt=$(printf 'What went wrong \033\n' | stray_in_stdin scripts/verify.sh)
[ -n "$marker" ] && [ -z "$exempt" ] && ok "stray-bytes: the marker-line exemption applies to verify.sh only" || bad "marker exemption scope is wrong"
# pr-preflight.sh: the reviewer must have seen the current diff. A throwaway repo whose origin is itself stands in for GitHub.
pf="$work/pf"; mkdir -p "$pf" && cp -r scripts "$pf/scripts"
(cd "$pf" && git init -q -b main . && git -c user.email=t@t -c user.name=t add -A >/dev/null 2>&1 && git -c user.email=t@t -c user.name=t commit -q -m base   && git remote add origin "$pf" && git fetch -q origin main && git switch -q -c feat && echo one >f.txt && git add f.txt   && git -c user.email=t@t -c user.name=t commit -q -m one)
pre() { (cd "$pf" && bash scripts/pr-preflight.sh "$@" 2>&1); }
out=$(pre); c=$?
[ "$c" -eq 1 ] && echo "$out" | grep -q 'NEVER RUN' && ok "preflight: exits 1 when the reviewer never ran" || bad "preflight before review: exit $c"
pre --reviewed >/dev/null
out=$(pre); c=$?
[ "$c" -eq 0 ] && echo "$out" | grep -q 'up to date' && ok "preflight: passes after --reviewed" || bad "preflight after review: exit $c"
(cd "$pf" && echo two >>f.txt && git -c user.email=t@t -c user.name=t commit -qam two)
out=$(pre); c=$?
[ "$c" -eq 1 ] && echo "$out" | grep -q 'STALE' && ok "preflight: exits 1 and says STALE once the diff changes" || bad "preflight after a new commit: exit $c"
# Every workflow action is pinned to a 40-character commit SHA (a tag can be moved), with its version as a comment.
# unpinned_uses <file>...: prints each `uses:` line that is not pinned that way (local ./ actions are exempt).
unpinned_uses() {
  grep -hE '^[[:space:]]*(-[[:space:]]+)?uses:' "$@" | grep -vE 'uses:[[:space:]]+[^[:space:]@]+@[0-9a-f]{40}[[:space:]]+#[[:space:]]*v[0-9]' | grep -vE 'uses:[[:space:]]+\./'
}
unpinned=$(unpinned_uses .github/workflows/*.yml)
[ -z "$unpinned" ] && ok "actions: every workflow action is pinned to a commit SHA" || bad "unpinned action: $(echo "$unpinned" | head -1 | cut -c1-100)"
printf '%s\n' '      - uses: actions/checkout@v7' '      - uses: a/b@3d3c42e5aac5ba805825da76410c181273ba90b1' >"$work/unpinned.yml"
n_unp=$(unpinned_uses "$work/unpinned.yml" | wc -l)
[ "$n_unp" -eq 2 ] && ok "actions: the pin check flags a tag and a SHA without a version comment" || bad "pin check flagged $n_unp of 2 bad samples"
# The harness job also runs main's copy of the harness against this tree (ADR-0027), on pull requests. Only the harness
# job's own lines count, and `if: false` anywhere in it fails the check. It is still a tripwire: .github/ is gated.
hjob=$(awk '/^  harness:/ { r = 1; next } r && /^  [a-z-]+:/ { r = 0 } r' .github/workflows/ci.yml)
echo "$hjob" | grep -q 'git show FETCH_HEAD:scripts/test-harness.sh' && echo "$hjob" | grep -q "if: github.event_name == 'pull_request'" && ! echo "$hjob" | grep -Eq 'if:.*false' \
  && ok "ci: the harness job runs the base branch's harness copy on pull requests" || bad "the harness job no longer runs the base branch's harness copy"
# Polling lives in watch-pr.sh only; any other script that sleeps or watches would bring polling loops back.
poll=$(grep -nE '(^|[[:space:];&|(])sleep[[:space:]]|--watch' scripts/*.sh scripts/lib/*.sh | grep -v '^scripts/watch-pr.sh:' | grep -v '^scripts/test-harness.sh:')
[ -z "$poll" ] && ok "polling: only watch-pr.sh sleeps or watches" || bad "polling outside watch-pr.sh: $(echo "$poll" | head -1 | cut -c1-80)"
# clean() strips escape sequences, bidi overrides, non-ASCII and over-long lines.
. scripts/lib/clean.sh
cleaned=$(printf 'a\033[2Jb\xe2\x80\xaec\xc2\x9bd\n' | clean)
[ "$cleaned" = 'a[2Jbcd' ] && ok "security: clean() strips escapes, bidi and C1 controls" || bad "clean() output was: $cleaned"
[ "$(printf '%0400d\n' 0 | clean | wc -c)" -le 201 ] && ok "security: clean() caps line length" || bad "clean() did not cap line length"
# The pattern reader returns whole patterns.
case "$gated" in '^('*')') ok "security: gated pattern is read whole, without evaluation" ;; *) bad "gated pattern looks wrong: $gated" ;; esac
# Hostile arguments are data, not commands or options.
out=$(bash scripts/pr-status.sh '1;echo INJECTED' 2>&1)
case "$out" in *"not a PR number"*) echo "$out" | grep -qx "INJECTED" && bad "pr-status ran an injected command" || ok "security: pr-status refuses a non-numeric PR argument" ;; *) bad "pr-status accepted a hostile argument: $out" ;; esac
bash scripts/watch-pr.sh 'abc' >/dev/null 2>&1; [ $? -eq 2 ] && ok "security: watch-pr refuses a non-numeric argument" || bad "watch-pr accepted a hostile argument"
bash scripts/demo-check.sh '-oevil' >/dev/null 2>&1; [ $? -eq 2 ] && ok "security: demo-check refuses an option-like URL" || bad "demo-check accepted an option-like URL"
bash scripts/demo-check.sh 'https://x.example/$(id)' >/dev/null 2>&1; [ $? -eq 2 ] && ok "security: demo-check refuses shell characters in the URL" || bad "demo-check accepted shell characters"
VERIFY_SIDES='../../x' bash scripts/verify.sh >/dev/null 2>&1; [ $? -eq 2 ] && ok "security: verify refuses an unknown side before using it in a path" || bad "verify accepted an unknown side"

# --- 4. scripts/verify.sh ---
# stdout only: with no main to compare against (a shallow CI checkout) verify.sh warns on stderr and fails closed.
out=$(VERIFY_SIDES="backend frontend" VERIFY_DRY_RUN=1 bash scripts/verify.sh 2>/dev/null)
[ "$out" = "verify would check: backend frontend" ] && ok "verify: dry run lists the forced sides" || bad "verify: dry run output was: $out"

VERIFY_SIDES=bogus bash scripts/verify.sh >/dev/null 2>&1
[ $? -eq 2 ] && ok "verify: an unknown side exits 2" || bad "verify: an unknown side did not exit 2"

# A failure blocks (exit 2) up to the limit, then is let through (exit 0). A fake pnpm that always fails stands in
# for a real failure, so this needs no Docker, Node or build.
printf '#!/bin/sh\necho "AssertionError: forced failure"\nexit 1\n' >"$work/bin/pnpm"
chmod +x "$work/bin/pnpm"
codes=""
for _ in 1 2 3; do
  PATH="$work/bin:$PATH" VERIFY_SIDES=frontend VERIFY_MAX_BLOCKS=2 bash scripts/verify.sh >"$work/v.out" 2>&1
  codes="$codes $?"
done
[ "$codes" = " 2 2 0" ] && ok "verify: a repeated failure blocks twice, then is let through (exit codes:$codes)" || bad "verify: loop guard exit codes were:$codes (expected  2 2 0)"
grep -q "NOT verified" "$work/v.out" && ok "verify: the let-through run says the work is not verified" || bad "verify: no 'NOT verified' warning"
PATH="$work/bin:$PATH" VERIFY_SIDES=frontend VERIFY_MAX_BLOCKS=2 bash scripts/verify.sh >"$work/v.out" 2>&1
grep -q "frontend-lint FAILED" "$work/v.out" && ok "verify: the summary names the failing step" || bad "verify: summary did not name the failing step"

echo
if [ "$fails" -eq 0 ]; then echo "harness tests: all passed"; exit 0; fi
echo "harness tests: $fails failed"
exit 1
