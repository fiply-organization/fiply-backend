#!/usr/bin/env bash
set -euo pipefail

ROOT="$(git rev-parse --show-toplevel)"
OUT="$(realpath -m "${1:-$ROOT/audit/results}")"
REV="${2:-HEAD}"
WT="$(mktemp -d)/audit-worktree"

git -C "$ROOT" worktree add -q --detach "$WT" "$REV"
trap 'git -C "$ROOT" worktree remove --force "$WT"' EXIT

mkdir -p "$WT/src/test/java/com/fiply" "$WT/src/test/resources/audit" "$OUT"
cp "$ROOT"/audit/measure/*.java "$WT/src/test/java/com/fiply/"
cp "$ROOT/audit/measure/volume-seed.sql" "$WT/src/test/resources/audit/"
if [ -n "${3:-}" ]; then cp "$3" "$WT/src/test/resources/audit/candidates.sql"; fi

cd "$WT"
AUDIT_OUT="$OUT" ./gradlew test --no-daemon --tests "${AUDIT_TESTS:-com.fiply.HotPathAuditTest}"
echo "Wyniki: $OUT"
