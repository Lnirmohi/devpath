#!/bin/sh
# Removes the Postgres and Redis containers that Testcontainers keeps between test runs
# (testcontainers.reuse.enable=true). They are found by Testcontainers' own label, so the Compose
# dev database is never touched. Safe to run any time; the next test run starts fresh ones.
command -v docker >/dev/null 2>&1 || exit 0
ids=$(docker ps -aq --filter label=org.testcontainers=true 2>/dev/null)
[ -z "$ids" ] && exit 0
# shellcheck disable=SC2086
docker rm -f $ids >/dev/null 2>&1 && echo "devpath: removed reused test containers (database migrations changed)."
exit 0
