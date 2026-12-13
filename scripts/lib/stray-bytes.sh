# Sourced by scripts/verify.sh, .githooks/pre-commit and scripts/test-harness.sh.
#
# A script written through a layer that mangles backslash escapes can end up with raw control or non-ASCII
# bytes (NUL, ESC, bidi marks). Nothing that runs may contain them. The one intentional exception is the
# failure-marker line of verify.sh, which carries "What went wrong" and two non-ASCII symbols.
#
# stray_in_stdin <label>   reads text on stdin; prints "label:line:text" for each offending line
# stray_in_files <file>... same, for files that exist (missing files are skipped)
stray_in_stdin() {
  # Only verify.sh may carry the marker line; the same phrase anywhere else is not exempt.
  local keep='^$'
  case "$1" in scripts/verify.sh | */scripts/verify.sh) keep='What went wrong' ;; esac
  LC_ALL=C grep -anE '[^[:print:][:space:]]' | grep -av "$keep" | while IFS= read -r line; do
    printf '%s:%s\n' "$1" "$line"
  done
  return 0
}

stray_in_files() {
  local f
  for f in "$@"; do
    [ -f "$f" ] || continue
    stray_in_stdin "$f" <"$f"
  done
}

# The files that run or steer the harness. Used by verify.sh and the harness test.
stray_scan_set() {
  ls scripts/*.sh scripts/lib/*.sh .githooks/* .github/workflows/*.yml 2>/dev/null
}
