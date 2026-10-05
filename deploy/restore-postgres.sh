#!/usr/bin/env bash
set -euo pipefail

CONTAINER="${BACKUP_PG_CONTAINER:-typer-postgres}"
APP_CONTAINER="${BACKUP_APP_CONTAINER:-typer-app}"
BACKUP_DIR="${BACKUP_DIR:-/var/backups/typer}"
CHECK_DB="typer_restore_check"

usage() {
    cat <<'EOF'
Usage:
  restore-postgres.sh [dump]                      restore into a scratch database, compare with the live one, drop it
  restore-postgres.sh --into-live --yes [dump]    replace the live database with the dump (stops the app meanwhile)

Without a dump the newest typer-*.dump in BACKUP_DIR is used.
EOF
}

log() {
    printf '%s restore: %s\n' "$(date -u +%Y-%m-%dT%H:%M:%SZ)" "$*"
}

into_live=false
confirmed=false
dump=""
for arg in "$@"; do
    case "$arg" in
        --into-live) into_live=true ;;
        --yes) confirmed=true ;;
        -h|--help) usage; exit 0 ;;
        *) dump="$arg" ;;
    esac
done

if [[ -z "$dump" ]]; then
    dump="$(ls -1t "$BACKUP_DIR"/typer-*.dump 2>/dev/null | head -n 1 || true)"
fi
if [[ -z "$dump" || ! -s "$dump" ]]; then
    log "no dump to restore (looked for typer-*.dump in $BACKUP_DIR)"
    exit 1
fi
if [[ -f "$dump.sha256" ]]; then
    (cd "$(dirname "$dump")" && sha256sum --check --quiet "$(basename "$dump").sha256")
    log "checksum matches"
fi

psql_in() {
    docker exec -i "$CONTAINER" sh -c "psql -U \"\$POSTGRES_USER\" -d $1 -v ON_ERROR_STOP=1 -At"
}

live_db="$(docker exec "$CONTAINER" sh -c 'printf %s "$POSTGRES_DB"')"

counts() {
    psql_in "$1" <<'SQL'
select 'users', count(*) from users
union all select 'user_predictions', count(*) from user_predictions
union all select 'groups', count(*) from groups
union all select 'group_members', count(*) from group_members
union all select 'fixtures', count(*) from fixtures
union all select 'flyway version', max(version::int) from flyway_schema_history where success;
SQL
}

if [[ "$into_live" == false ]]; then
    trap 'docker exec "$CONTAINER" sh -c "dropdb -U \"\$POSTGRES_USER\" --if-exists --force $CHECK_DB" || true' EXIT
    log "restoring $dump into the scratch database $CHECK_DB"
    docker exec "$CONTAINER" sh -c "dropdb -U \"\$POSTGRES_USER\" --if-exists --force $CHECK_DB && createdb -U \"\$POSTGRES_USER\" $CHECK_DB"
    docker exec -i "$CONTAINER" sh -c "pg_restore -U \"\$POSTGRES_USER\" -d $CHECK_DB --no-owner --no-privileges --exit-on-error" < "$dump"
    log "row counts, restored vs live (live has moved on since the dump, so it may be ahead):"
    paste -d '|' <(counts "$CHECK_DB") <(counts "$live_db" | cut -d '|' -f 2) \
        | awk -F'|' '{ printf "  %-18s restored %-8s live %s\n", $1, $2, $3 }'
    restored_users="$(counts "$CHECK_DB" | awk -F'|' '$1 == "users" { print $2 }')"
    if [[ "${restored_users:-0}" -lt 1 ]]; then
        log "the restored database has no users"
        exit 1
    fi
    log "restore check passed"
    exit 0
fi

if [[ "$confirmed" == false ]]; then
    log "replacing the live database needs --yes as well"
    exit 1
fi

log "stopping $APP_CONTAINER"
docker stop "$APP_CONTAINER" > /dev/null
trap 'log "starting $APP_CONTAINER"; docker start "$APP_CONTAINER" > /dev/null' EXIT

log "replacing $live_db with $dump"
docker exec "$CONTAINER" sh -c 'dropdb -U "$POSTGRES_USER" --force "$POSTGRES_DB" && createdb -U "$POSTGRES_USER" "$POSTGRES_DB"'
docker exec -i "$CONTAINER" sh -c 'pg_restore -U "$POSTGRES_USER" -d "$POSTGRES_DB" --no-owner --no-privileges --exit-on-error' < "$dump"
counts "$live_db" | awk -F'|' '{ printf "  %-18s %s\n", $1, $2 }'
log "live database restored; rankings in Redis catch up at the nightly points reconciliation"
