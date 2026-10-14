#!/usr/bin/env bash
set -euo pipefail

LOAD="$(cd "$(dirname "$0")" && pwd)"
NAME="${NAME:-s2-goal}"
BETTORS="${BETTORS:-2000}"
BACKGROUND_VUS="${BACKGROUND_VUS:-1000}"
LEAGUE="${LEAGUE:-1001}"
RAW="$LOAD/results/raw/$NAME"
OUT="$LOAD/results/$NAME"
mkdir -p "$RAW" "$OUT"
PG=(docker exec -i fiply-load-postgres-1 psql -q -U fiply -d fiply -At)

FIXTURE="$("${PG[@]}" -c "
SELECT f.api_id FROM fixtures f JOIN seasons s ON s.id = f.season_id JOIN leagues l ON l.id = s.league_id
WHERE l.api_id = $LEAGUE AND f.status = 'UPCOMING' AND f.kickoff_at > now() + interval '90 seconds'
ORDER BY f.kickoff_at LIMIT 1")"
KICKOFF="$("${PG[@]}" -c "SELECT kickoff_at FROM fixtures WHERE api_id = $FIXTURE")"
echo "fixture $FIXTURE kicks off at $KICKOFF with $BETTORS bettors"

"${PG[@]}" -c "
INSERT INTO user_predictions (id, user_id, scope, fixture_api_id, fixture_league_api_id, fixture_season_year,
                              kickoff_at, bet_type, predicted_home_goals, predicted_away_goals,
                              predicted_cards_bucket, result, global_points, max_points, created_at, updated_at)
SELECT gen_random_uuid(), ('a0000000-0000-0000-0000-' || lpad(to_hex(u), 12, '0'))::uuid, 'MATCH', f.api_id,
       $LEAGUE, s.year, f.kickoff_at, b.bet_type,
       CASE WHEN b.bet_type = 'EXACT_SCORE' THEN u % 4 END,
       CASE WHEN b.bet_type = 'EXACT_SCORE' THEN (u / 4) % 3 END,
       CASE WHEN b.bet_type = 'CARDS' THEN (ARRAY['NONE','ONE_TO_FOUR','FIVE_OR_MORE'])[1 + u % 3] END,
       'PENDING', 0, 0, now(), now()
FROM fixtures f JOIN seasons s ON s.id = f.season_id
CROSS JOIN generate_series(1, $BETTORS) u
CROSS JOIN (VALUES ('EXACT_SCORE'), ('CARDS')) b(bet_type)
WHERE f.api_id = $FIXTURE
ON CONFLICT DO NOTHING"
"${PG[@]}" -c "SELECT pg_stat_statements_reset()" >/dev/null

SINCE="$(date -u +%Y-%m-%dT%H:%M:%SZ)"
docker logs -t -f --since "$SINCE" fiply-load-backend-1 > "$RAW/backend.log" 2>&1 &
LOGS=$!
rm -f "$RAW/monitor.stop"
python3 "$LOAD/monitor.py" "$RAW/monitor.csv" "$RAW/monitor.stop" &
MONITOR=$!
python3 "$LOAD/fixture-sampler.py" "$FIXTURE" "$RAW/fixture.csv" "$RAW/monitor.stop" &
SAMPLER=$!

KICKOFF_EPOCH="$(date -d "$KICKOFF" +%s)"
MATCH_SECONDS="${MATCH_SECONDS:-1260}"
DURATION=$(( KICKOFF_EPOCH - $(date +%s) + MATCH_SECONDS ))
echo "background traffic: $BACKGROUND_VUS VUs for ${DURATION}s"
set +e
taskset -c "${LOAD_CLIENT_CPUS:-0}" k6 run --no-color -q -e STEP_VUS="$BACKGROUND_VUS" -e PEAK_VUS="$BACKGROUND_VUS" \
  -e RAMP=60s -e HOLD="$(( DURATION - 90 ))s" --summary-export "$OUT/k6-summary.json" \
  --out csv="$RAW/k6.csv.gz" "$LOAD/saturday.js" > "$OUT/k6-output.txt" 2>&1
set -e

for _ in $(seq 1 120); do
  PENDING="$("${PG[@]}" -c "SELECT count(*) FROM event_publication WHERE completion_date IS NULL")"
  [ "$PENDING" = "0" ] && break
  sleep 5
done
sleep 5
touch "$RAW/monitor.stop"; wait "$MONITOR" "$SAMPLER" || true
kill "$LOGS" 2>/dev/null || true

"${PG[@]}" -F $'\t' -c "
SELECT 'settled', count(*), min(settled_at), max(settled_at) FROM user_predictions WHERE fixture_api_id = $FIXTURE AND settled_at IS NOT NULL
UNION ALL
SELECT 'ranks', count(*), min(updated_at), max(updated_at) FROM player_rank_seasons
 WHERE user_id IN (SELECT DISTINCT user_id FROM user_predictions WHERE fixture_api_id = $FIXTURE)
   AND updated_at > (SELECT finished_announced_at FROM fixtures WHERE api_id = $FIXTURE)
UNION ALL
SELECT 'points', count(*), min(points_calculated_at), max(points_calculated_at) FROM users
 WHERE id IN (SELECT DISTINCT user_id FROM user_predictions WHERE fixture_api_id = $FIXTURE)
   AND points_calculated_at > (SELECT finished_announced_at FROM fixtures WHERE api_id = $FIXTURE)" > "$OUT/settlement.tsv"
"${PG[@]}" -F $'\t' -c "
SELECT calls, round(total_exec_time::numeric, 0), round(mean_exec_time::numeric, 2), round(max_exec_time::numeric, 1), rows,
       regexp_replace(left(query, 400), '\s+', ' ', 'g')
FROM pg_stat_statements WHERE dbid = (SELECT oid FROM pg_database WHERE datname = 'fiply')
ORDER BY total_exec_time DESC LIMIT 30" > "$OUT/pg-top.tsv"
cp "$RAW/monitor.csv" "$OUT/monitor.csv"
cp "$RAW/fixture.csv" "$OUT/fixture.csv"
python3 "$LOAD/goal-latency.py" "$FIXTURE" "$RAW/fixture.csv" "$RAW/backend.log" "$OUT/settlement.tsv" > "$OUT/latency.md"
python3 "$LOAD/summarize.py" "$RAW/k6.csv.gz" "$OUT/monitor.csv" > "$OUT/summary.md"
grep -E " (WARN|ERROR) " "$RAW/backend.log" | sed -E 's/^[^ ]+ +[^ ]+ +//' | cut -c1-300 | sort | uniq -c | sort -rn | head -40 > "$OUT/backend-warnings.txt" || true
cat "$OUT/latency.md"
