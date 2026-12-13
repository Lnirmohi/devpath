# scripts/

Run from Git Bash. Each script prints a few lines and exits non-zero on failure. Reach for these before ad-hoc `gh`, `curl` or sleep loops.

| Script | Use it to |
| --- | --- |
| `verify.sh` | Check the changed side (backend, frontend), and scan scripts, hooks and workflows for stray control bytes. The Stop hook runs it. |
| `pr-status.sh [N...]` | One line per open PR of yours, or per given PR. |
| `watch-pr.sh N` | Wait for a PR's checks to finish, then print one status line. The only script that sleeps or watches. |
| `repo-status.sh` | Required checks, `strict`, labels, recent CI and gate runs. |
| `pr-preflight.sh [diff-file]` | Before opening a PR: size, gate labelling, behind-count, and whether the reviewer has seen the current diff (exits 1 if not). Saves the diff for the reviewer when given a path. |
| `pr-preflight.sh --reviewed` | Record that the reviewer returned no BLOCKERs on the current diff. |
| `demo-check.sh` | One probe of the hosted demo, never retried. |
| `reset-test-containers.sh` | Remove reused Testcontainers after a migration change. |
| `test-harness.sh` | Test the gate, `verify.sh`, these scripts and the stray-byte scan. CI runs it. |

Write scripts with the Write tool. An inline `python -` or `cat >` heredoc can inject stray control bytes, which `verify.sh` and the `.githooks/pre-commit` hook reject.
