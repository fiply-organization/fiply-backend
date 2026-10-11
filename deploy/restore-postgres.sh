#!/usr/bin/env bash
set -euo pipefail

PROJECT="${BACKUP_COMPOSE_PROJECT:-fiply-prod}"
CONTAINER="${BACKUP_PG_CONTAINER:-$PROJECT-postgres-1}"
APP_CONTAINER="${BACKUP_APP_CONTAINER:-$PROJECT-backend-1}"
BACKUP_DIR="${BACKUP_DIR:-/var/backups/$PROJECT}"
CHECK_DB="fiply_restore_check"

usage() {
    cat <<'EOF'
Usage:
  restore-postgres.sh [dump]                      restore into a scratch database, compare with the live one, drop it
  restore-postgres.sh --into-live --yes [dump]    replace the live database with the dump (stops the app meanwhile)

Without a dump the newest fiply-*.dump in BACKUP_DIR is used.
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
    dump="$(ls -1t "$BACKUP_DIR"/fiply-*.dump 2>/dev/null | head -n 1 || true)"
fi
if [[ -z "$dump" || ! -s "$dump" ]]; then
    log "no dump to restore (looked for fiply-*.dump in $BACKUP_DIR)"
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

REDIS_CONTAINER="${BACKUP_REDIS_CONTAINER:-$PROJECT-redis-1}"
INCOMING_DB="fiply_restore_incoming"
stamp="$(date -u +%Y%m%dT%H%M%SZ)"
kept_db="${live_db}_before_${stamp}"

as_admin() {
    docker exec -i "$CONTAINER" sh -c 'psql -U "$POSTGRES_USER" -d postgres -v ON_ERROR_STOP=1 -q --single-transaction'
}

drop_incoming() {
    docker exec "$CONTAINER" sh -c "dropdb -U \"\$POSTGRES_USER\" --if-exists --force $INCOMING_DB" || true
}

app_stopped=false
swapped=false
finish() {
    local status=$?
    if [[ $status -ne 0 ]]; then
        if [[ "$swapped" == true ]]; then
            log "FAILED after the swap; the database from before the restore is kept as $kept_db"
            log "the app stays stopped: check the restored $live_db, or rename $kept_db back, then start $APP_CONTAINER"
            exit $status
        fi
        drop_incoming
        log "FAILED before touching $live_db; it is unchanged"
    fi
    if [[ "$app_stopped" == true ]]; then
        log "starting $APP_CONTAINER"
        docker start "$APP_CONTAINER" > /dev/null
    fi
}
trap finish EXIT

log "stopping $APP_CONTAINER"
docker stop "$APP_CONTAINER" > /dev/null
app_stopped=true

log "restoring $dump into $INCOMING_DB first; $live_db is not touched until that succeeds"
drop_incoming
docker exec "$CONTAINER" sh -c "createdb -U \"\$POSTGRES_USER\" $INCOMING_DB"
docker exec -i "$CONTAINER" sh -c "pg_restore -U \"\$POSTGRES_USER\" -d $INCOMING_DB --no-owner --no-privileges --exit-on-error" < "$dump"
restored_users="$(counts "$INCOMING_DB" | awk -F'|' '$1 == "users" { print $2 }')"
if [[ "${restored_users:-0}" -lt 1 ]]; then
    log "the dump restored without a single user; refusing to swap it in"
    exit 1
fi

log "swapping: $live_db becomes $kept_db, $INCOMING_DB becomes $live_db"
as_admin > /dev/null <<SQL
select pg_terminate_backend(pid) from pg_stat_activity
where datname in ('$live_db', '$INCOMING_DB') and pid <> pg_backend_pid();
alter database "$live_db" rename to "$kept_db";
alter database "$INCOMING_DB" rename to "$live_db";
SQL
swapped=true

log "signing every player out: refresh tokens issued after the dump no longer exist, and tokens revoked after it would work again"
psql_in "$live_db" <<'SQL' > /dev/null
update refresh_tokens set revoked_at = now() where revoked_at is null;
SQL

known="$(psql_in "$live_db" <<'SQL'
select id from users where status <> 'DELETED';
SQL
)"
ghosts=()
while IFS= read -r member; do
    [[ -z "$member" ]] && continue
    if ! grep -qxF "$member" <<< "$known"; then
        ghosts+=("$member")
    fi
done < <(docker exec "$REDIS_CONTAINER" redis-cli --raw ZRANGE leaderboard:global 0 -1 | tr -d '\r')
if [[ ${#ghosts[@]} -gt 0 ]]; then
    log "removing ${#ghosts[@]} ranking entries of players the dump does not have"
    docker exec "$REDIS_CONTAINER" redis-cli ZREM leaderboard:global "${ghosts[@]}" > /dev/null
    docker exec "$REDIS_CONTAINER" redis-cli ZREM leaderboard:global:previous "${ghosts[@]}" > /dev/null
    docker exec "$REDIS_CONTAINER" redis-cli HDEL leaderboard:calculated-at "${ghosts[@]}" > /dev/null
fi

counts "$live_db" | awk -F'|' '{ printf "  %-18s %s\n", $1, $2 }'

deleted_before="$(psql_in "$kept_db" <<'SQL' || true
select id from users where status = 'DELETED';
SQL
)"
active_now="$(psql_in "$live_db" <<'SQL'
select id from users where status <> 'DELETED';
SQL
)"
undone="$(comm -12 <(sort <<< "$deleted_before") <(sort <<< "$active_now") | sed '/^$/d')"
if [[ -n "$undone" ]]; then
    log "WARNING: these accounts were deleted after the dump and are active again; delete them again (GDPR):"
    sed 's/^/  /' <<< "$undone"
fi

log "live database restored; the old one is kept as $kept_db until you drop it:"
log "  docker exec $CONTAINER dropdb -U <user> $kept_db"
log "points in the rankings are republished at the nightly reconciliation (04:45)"
log "deletions the old database no longer shows (a lost disk) are only in the app log: \"Account <id> deleted\""
