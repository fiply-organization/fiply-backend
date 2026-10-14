#!/usr/bin/env bash
set -euo pipefail

ROOT="$(git rev-parse --show-toplevel)"
LOAD="$ROOT/audit/load"
WORK="$LOAD/.work"
mkdir -p "$WORK"

if [ ! -f "$WORK/jwt-test-key.pem" ]; then
  openssl genpkey -algorithm RSA -pkeyopt rsa_keygen_bits:2048 -out "$WORK/jwt-test-key.pem" 2>/dev/null
fi
export AUTH_RSA_PRIVATE_KEY="$(cat "$WORK/jwt-test-key.pem")"

if [ "${SKIP_BUILD:-0}" != "1" ]; then
  (cd "$ROOT" && ./gradlew bootJar -q --no-daemon)
fi
cp "$ROOT"/build/libs/fiply-backend-*-SNAPSHOT.jar "$WORK/application.jar"

compose() {
  docker compose --project-directory "$ROOT" --env-file "$LOAD/load.env.example" \
    -f "$ROOT/docker-compose.yml" -f "$LOAD/docker-compose.load.yml" "$@"
}

compose down -v --remove-orphans >/dev/null 2>&1 || true
compose up -d --build --wait postgres redis football-mock mailpit backend

compose exec -T postgres psql -q -U fiply -d fiply -c "CREATE EXTENSION IF NOT EXISTS pg_stat_statements"
if [ "${SKIP_SEED:-0}" != "1" ]; then
  echo "seeding volume..."
  time compose exec -T postgres psql -q -v ON_ERROR_STOP=1 -U fiply -d fiply < "$ROOT/audit/measure/volume-seed.sql"
  compose exec -T postgres psql -q -v ON_ERROR_STOP=1 -U fiply -d fiply < "$LOAD/load-seed.sql"
fi

python3 "$LOAD/tokens.py" "$WORK/jwt-test-key.pem" "$WORK/tokens.json"
compose exec -T postgres psql -q -U fiply -d fiply -c "SELECT pg_stat_statements_reset()" >/dev/null
echo "ready: http://localhost:8080"
