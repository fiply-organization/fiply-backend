#!/usr/bin/env bash
set -euo pipefail

PROJECT="${BACKUP_COMPOSE_PROJECT:-fiply-prod}"
CONTAINER="${BACKUP_PG_CONTAINER:-$PROJECT-postgres-1}"
BACKUP_DIR="${BACKUP_DIR:-/var/backups/$PROJECT}"
KEEP_DAYS="${BACKUP_KEEP_DAYS:-14}"
REMOTE="${BACKUP_RCLONE_REMOTE:-}"
REMOTE_KEEP_DAYS="${BACKUP_REMOTE_KEEP_DAYS:-60}"
PING_URL="${BACKUP_PING_URL:-}"
MEDIA_VOLUME="${BACKUP_MEDIA_VOLUME:-${PROJECT}_media-data}"
MEDIA_IMAGE="${BACKUP_MEDIA_IMAGE:-postgres:16-alpine}"

log() {
    printf '%s backup: %s\n' "$(date -u +%Y-%m-%dT%H:%M:%SZ)" "$*"
}

ping_monitor() {
    if [[ -n "$PING_URL" ]]; then
        curl -fsS -m 10 --retry 3 "$PING_URL$1" > /dev/null || log "could not reach the monitor at $PING_URL$1"
    fi
}

partial=""
cleanup() {
    local status=$?
    if [[ -n "$partial" ]]; then
        rm -f "$partial"
    fi
    if [[ $status -ne 0 ]]; then
        log "FAILED with exit code $status"
        ping_monitor "/fail"
    fi
}
trap cleanup EXIT

umask 077
mkdir -p "$BACKUP_DIR"

stamp="$(date -u +%Y%m%dT%H%M%SZ)"
file="$BACKUP_DIR/fiply-$stamp.dump"
partial="$file.partial"

log "dumping from container $CONTAINER"
docker exec "$CONTAINER" sh -c \
    'pg_dump -U "$POSTGRES_USER" -d "$POSTGRES_DB" --format=custom --compress=9 --no-owner --no-privileges' \
    > "$partial"

if [[ ! -s "$partial" ]]; then
    log "the dump is empty"
    exit 1
fi

log "checking that the dump reads back"
tables="$(docker exec -i "$CONTAINER" pg_restore --list < "$partial" | grep -c ' TABLE DATA ' || true)"
if [[ "$tables" -lt 1 ]]; then
    log "the dump lists no table data"
    exit 1
fi

mv "$partial" "$file"
partial=""
(cd "$BACKUP_DIR" && sha256sum "$(basename "$file")" > "$(basename "$file").sha256")
log "wrote $file ($(du -h "$file" | cut -f1), $tables tables with data)"

if [[ -n "$REMOTE" ]]; then
    log "copying to $REMOTE"
    rclone copy "$file" "$REMOTE"
    rclone copy "$file.sha256" "$REMOTE"
    rclone delete "$REMOTE" --min-age "${REMOTE_KEEP_DAYS}d" --include 'fiply-*.dump*'
fi

find "$BACKUP_DIR" -maxdepth 1 -name 'fiply-*.dump*' -mtime +"$KEEP_DAYS" -print -delete \
    | sed 's/^/removed old local copy: /' || true

backup_media() {
    local archive="$BACKUP_DIR/fiply-media-$stamp.tar.gz"
    if ! docker volume inspect "$MEDIA_VOLUME" > /dev/null 2>&1; then
        log "no media volume $MEDIA_VOLUME, skipping the media copy"
        return 0
    fi
    log "archiving media volume $MEDIA_VOLUME"
    if ! docker run --rm --entrypoint tar -v "$MEDIA_VOLUME:/media:ro" "$MEDIA_IMAGE" czf - -C /media . \
        > "$archive.partial"; then
        rm -f "$archive.partial"
        log "the media copy FAILED, the database copy stands"
        return 0
    fi
    mv "$archive.partial" "$archive"
    log "wrote $archive ($(du -h "$archive" | cut -f1))"
    if [[ -n "$REMOTE" ]]; then
        rclone copy "$archive" "$REMOTE" || log "could not copy the media archive to $REMOTE"
        rclone delete "$REMOTE" --min-age "${REMOTE_KEEP_DAYS}d" --include 'fiply-media-*.tar.gz' || true
    fi
    find "$BACKUP_DIR" -maxdepth 1 -name 'fiply-media-*.tar.gz' -mtime +"$KEEP_DAYS" -print -delete \
        | sed 's/^/removed old local media copy: /' || true
}
backup_media

ping_monitor ""
log "done"
