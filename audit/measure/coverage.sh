#!/usr/bin/env bash
set -euo pipefail

ROOT="$(git rev-parse --show-toplevel)"
OUT="$(realpath -m "${1:-$ROOT/audit/results}")"
REV="${2:-HEAD}"
WT="$(mktemp -d)/coverage-worktree"

git -C "$ROOT" worktree add -q --detach "$WT" "$REV"
trap 'git -C "$ROOT" worktree remove --force "$WT"' EXIT
mkdir -p "$OUT"

cd "$WT"
set +e
./gradlew test --no-daemon --continue --init-script "$ROOT/audit/measure/jacoco.init.gradle"
STATUS=$?
set -e
python3 "$ROOT/audit/measure/summarize.py" "$WT/build" > "$OUT/tests-and-coverage.md"
echo "gradle exit $STATUS" >> "$OUT/tests-and-coverage.md"
cat "$OUT/tests-and-coverage.md"
