#!/usr/bin/env bash
set -euo pipefail

NAME="$1"; shift
LOAD="$(cd "$(dirname "$0")" && pwd)"
RAW="$LOAD/results/raw/$NAME"
OUT="$LOAD/results/$NAME"
mkdir -p "$RAW" "$OUT"
PG=(docker exec -i fiply-load-postgres-1 psql -q -U fiply -d fiply)

"${PG[@]}" -c "SELECT pg_stat_statements_reset()" >/dev/null
SINCE="$(date -u +%Y-%m-%dT%H:%M:%SZ)"
rm -f "$RAW/monitor.stop"
python3 "$LOAD/monitor.py" "$RAW/monitor.csv" "$RAW/monitor.stop" &
MONITOR=$!

set +e
taskset -c "${LOAD_CLIENT_CPUS:-0}" k6 run --no-color -q \
  --summary-export "$OUT/k6-summary.json" --out csv="$RAW/k6.csv.gz" "$@" > "$OUT/k6-output.txt" 2>&1
K6_STATUS=$?
set -e

touch "$RAW/monitor.stop"; wait "$MONITOR" || true
cp "$RAW/monitor.csv" "$OUT/monitor.csv"
"${PG[@]}" -A -F $'\t' -c "
SELECT calls, round(total_exec_time::numeric, 0) AS total_ms, round(mean_exec_time::numeric, 2) AS mean_ms,
       round(max_exec_time::numeric, 1) AS max_ms, rows, shared_blks_read, temp_blks_written,
       regexp_replace(left(query, 400), '\s+', ' ', 'g') AS query
FROM pg_stat_statements WHERE dbid = (SELECT oid FROM pg_database WHERE datname = 'fiply')
ORDER BY total_exec_time DESC LIMIT 30" > "$OUT/pg-top.tsv"
docker logs --since "$SINCE" fiply-load-backend-1 2>&1 | grep -E " (WARN|ERROR) " | sed -E 's/^[^ ]+ +//' \
  | cut -c1-300 | sort | uniq -c | sort -rn | head -40 > "$OUT/backend-warnings.txt" || true
python3 "$LOAD/summarize.py" "$RAW/k6.csv.gz" "$OUT/monitor.csv" > "$OUT/summary.md"
echo "k6 exit $K6_STATUS; results in $OUT"
