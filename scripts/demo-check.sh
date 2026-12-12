#!/usr/bin/env bash
# Probes the hosted demo ONCE and says in one line what the deployed build contains. Never retries: a free-tier
# instance can take two minutes to wake, and the cause of a stale or failed deploy is only visible in the hosting
# dashboard, so a silent or old demo is a question for the person who can open it.
#   DEMO_URL=https://your-demo.example scripts/demo-check.sh      (or pass the URL as the first argument)
# The two route probes POST an empty body to /api/auth/register and /api/auth/login; both are refused without creating
# anything, but they count against any rate limit on login.
# Exit 0: the demo answered. Exit 1: no answer within 40 seconds. Exit 2: no URL given.
set -u
url=${1:-${DEMO_URL:-}}
[ -n "$url" ] || { echo "usage: DEMO_URL=<url> scripts/demo-check.sh   (or pass the URL)" >&2; exit 2; }
url=${url%/}
# Only a plain http(s) URL: anything else (for example a leading "-" that curl would read as an option) is refused.
case "$url" in
  http://* | https://*) ;;
  *) echo "demo-check: the URL must start with http:// or https://" >&2; exit 2 ;;
esac
# Letters, digits and . _ ~ : / - only: no credentials (@), query string, spaces, quotes or shell characters.
case "$url" in *[!A-Za-z0-9._~:/-]*) echo "demo-check: the URL may only contain letters, digits and . _ ~ : / -" >&2; exit 2 ;; esac
# A hosted demo is a public name. Loopback, private and numeric hosts are refused so this probe cannot be pointed at
# internal services (set DEMO_ALLOW_LOCAL=1 to test against a local server).
host=${url#*://}
host=${host%%/*}
host=${host%%:*}
if [ -z "${DEMO_ALLOW_LOCAL:-}" ]; then
  case "$host" in
    localhost | *.localhost | *.local | *.internal) echo "demo-check: local hosts are refused" >&2; exit 2 ;;
  esac
  case "$host" in
    *[!0-9.]*) ;;
    *) echo "demo-check: numeric (IP) hosts are refused" >&2; exit 2 ;;
  esac
fi

status() { # prints just the HTTP status code of a request; empty if no answer
  curl -s -m 40 -o /dev/null -D - "$@" 2>/dev/null | sed -n '1s/^HTTP[^ ]* \([0-9]*\).*/\1/p'
}

health=$(status "$url/actuator/health")
if [ -z "$health" ]; then
  echo "demo: no answer within 40s (asleep, restarting or down). Ask whoever can open the hosting dashboard for the latest deploy status."
  exit 1
fi

# These routes exist only in newer builds, so their answers show how recent the deployed build is.
signup=$(status -X POST -H 'Content-Type: application/json' -d '{}' "$url/api/auth/register")
login=$(status -X POST -H 'Content-Type: application/json' -d '{}' "$url/api/auth/login")
has_signup=no; [ "$signup" = "400" ] && has_signup=yes
# The login guard answers 403 before anything else; a build without the route answers a generic 401.
has_login=no; [ "$login" = "403" ] && has_login=yes
echo "demo: up (health $health). sign-up route: $has_signup (got ${signup:-none}); login route: $has_login (got ${login:-none})"
