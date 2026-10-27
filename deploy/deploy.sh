#!/usr/bin/env bash
set -euo pipefail

cd "$(dirname "$0")/.."

REGISTRY="${DEPLOY_REGISTRY:-ghcr.io/fiply-organization}"
HEALTH_TIMEOUT="${DEPLOY_HEALTH_TIMEOUT:-240}"
DRAIN_SECONDS="${DEPLOY_DRAIN_SECONDS:-5}"
STOP_TIMEOUT="${DEPLOY_STOP_TIMEOUT:-45}"
LOG_KEEP_DAYS="${DEPLOY_LOG_KEEP_DAYS:-30}"
MODE="${1:-}"
TAG="${2:-}"

log() {
    printf '%s deploy: %s\n' "$(date -u +%Y-%m-%dT%H:%M:%SZ)" "$*"
}

project="$(docker compose config | sed -n 's/^name: //p' | head -n 1)"
if [[ -z "$project" ]]; then
    log "could not tell the compose project name"
    exit 1
fi

archive_logs() {
    local container="$1" name
    name="$(docker inspect -f '{{.Name}}' "$container" | tr -d /)"
    mkdir -p logs
    docker logs "$container" 2>&1 | gzip > "logs/$name-$(date -u +%Y%m%dT%H%M%SZ).log.gz" || true
    find logs -name '*.log.gz' -mtime +"$LOG_KEEP_DAYS" -delete || true
}

container_of() {
    echo "$project-backend-$1"
}

local_image_of() {
    echo "$project-backend:$1"
}

other_color() {
    if [[ "$1" == blue ]]; then echo green; else echo blue; fi
}

is_running() {
    [[ "$(docker inspect -f '{{.State.Running}}' "$1" 2> /dev/null || true)" == true ]]
}

started_at() {
    docker inspect -f '{{.State.StartedAt}}' "$1"
}

live_color() {
    local blue green
    blue="$(container_of blue)"
    green="$(container_of green)"
    if is_running "$blue" && is_running "$green"; then
        if [[ "$(started_at "$blue")" < "$(started_at "$green")" ]]; then echo blue; else echo green; fi
    elif is_running "$blue"; then
        echo blue
    elif is_running "$green"; then
        echo green
    fi
}

legacy_backends() {
    docker ps -q --filter "label=com.docker.compose.project=$project" \
        --filter "label=com.docker.compose.service=backend"
}

wait_healthy() {
    local name="$1"
    local waited=0
    while (( waited < HEALTH_TIMEOUT )); do
        local state health
        state="$(docker inspect -f '{{.State.Status}}' "$name")"
        health="$(docker inspect -f '{{if .State.Health}}{{.State.Health.Status}}{{else}}none{{end}}' "$name")"
        if [[ "$state" != "running" ]]; then
            log "$name stopped with state $state"
            return 1
        fi
        if [[ "$health" == "healthy" ]]; then
            return 0
        fi
        if [[ "$health" == "unhealthy" ]]; then
            log "$name reported unhealthy"
            return 1
        fi
        sleep 2
        waited=$(( waited + 2 ))
    done
    log "$name was not healthy after ${HEALTH_TIMEOUT}s"
    return 1
}

proxy_sees_current_files() {
    docker compose exec -T proxy cat /etc/caddy/Caddyfile | cmp -s - deploy/Caddyfile || return 1
    if [[ -f deploy/Caddyfile.edge ]] && docker compose exec -T proxy test -f /etc/caddy/sites/edge.caddy; then
        docker compose exec -T proxy cat /etc/caddy/sites/edge.caddy | cmp -s - deploy/Caddyfile.edge || return 1
    fi
}

proxy_definition_changed() {
    local running wanted
    running="$(docker inspect -f '{{index .Config.Labels "com.docker.compose.config-hash"}}' \
        "$(docker compose ps -q proxy)")"
    wanted="$(docker compose config --hash proxy | awk '{print $2}')"
    [[ -n "$wanted" && "$running" != "$wanted" ]]
}

reload_proxy() {
    if [[ -z "$(docker compose ps -q proxy 2> /dev/null)" ]]; then
        return 0
    fi
    if proxy_definition_changed; then
        log "the proxy's definition changed (volumes, ports or environment), recreating it"
        docker compose up -d --no-deps --force-recreate proxy
    elif proxy_sees_current_files; then
        log "reloading the proxy configuration"
        docker compose exec -T proxy caddy reload --config /etc/caddy/Caddyfile --adapter caddyfile
    else
        log "the proxy still holds the replaced Caddyfile, recreating it"
        docker compose up -d --no-deps --force-recreate proxy
    fi
}

reload_monitoring() {
    if [[ -n "$(docker compose ps -q prometheus 2> /dev/null)" ]]; then
        log "reloading the Prometheus configuration"
        docker compose kill -s SIGHUP prometheus > /dev/null
    fi
}

uses_mock() {
    docker compose config --services | grep -qx football-mock
}

credentials="$(mktemp -d)"
trap 'rm -rf "$credentials"' EXIT

pull_release() {
    if [[ ! -t 0 ]]; then
        local user token
        IFS= read -r user || true
        IFS= read -r token || true
        if [[ -n "$user" && -n "$token" ]]; then
            printf '%s' "$token" | DOCKER_CONFIG="$credentials" docker login "${REGISTRY%%/*}" -u "$user" --password-stdin > /dev/null
        fi
    fi
    log "pulling release $TAG"
    DOCKER_CONFIG="$credentials" docker pull --quiet "$REGISTRY/fiply-backend:$TAG" > /dev/null
    if uses_mock; then
        DOCKER_CONFIG="$credentials" docker pull --quiet "$REGISTRY/fiply-football-mock:$TAG" > /dev/null
        docker image tag "$REGISTRY/fiply-football-mock:$TAG" "$project-football-mock:current"
    fi
    rm -rf "$credentials"
}

release_of() {
    docker image inspect -f '{{range .RepoTags}}{{println .}}{{end}}' "$(local_image_of "$1")" 2> /dev/null \
        | grep "^$REGISTRY/fiply-backend:" | head -n 1 | sed 's/.*://' | cut -c1-7
}

start_supporting() {
    local supporting
    supporting="$(docker compose config --services | grep -vxE 'proxy|backend' || true)"
    if [[ -n "$supporting" ]]; then
        log "bringing up supporting services: $(echo "$supporting" | tr '\n' ' ')"
        docker compose up -d --no-deps $supporting
    fi
}

drop_images_except() {
    local repository="$1"
    local keep="$2"
    docker image ls --no-trunc --format '{{.Repository}}:{{.Tag}} {{.ID}}' "$repository" \
        | while read -r ref id; do
            if ! grep -qxF "$id" <<< "$keep"; then
                docker image rm "$ref" > /dev/null 2>&1 || true
            fi
        done
}

prune_releases() {
    drop_images_except "$REGISTRY/fiply-backend" \
        "$(docker image inspect -f '{{.Id}}' "$(local_image_of blue)" "$(local_image_of green)" 2> /dev/null || true)"
    drop_images_except "$REGISTRY/fiply-football-mock" \
        "$(docker image inspect -f '{{.Id}}' "$project-football-mock:current" 2> /dev/null || true)"
    for leftover in latest previous failed; do
        docker image rm "$project-backend:$leftover" > /dev/null 2>&1 || true
    done
    docker image prune -f > /dev/null
}

switch_to() {
    local target="$1"
    local name live old
    name="$(container_of "$target")"
    live="$(live_color)"
    old="$(legacy_backends)"
    if [[ -n "$live" && "$live" != "$target" ]]; then
        old="$old $(container_of "$live")"
    fi

    docker rm -f "$name" > /dev/null 2>&1 || true
    log "starting $name on release $(release_of "$target")"
    docker compose up -d --no-deps "backend-$target"

    if ! wait_healthy "$name"; then
        docker logs --tail 80 "$name" || true
        archive_logs "$name"
        log "removing $name, the running backend keeps serving"
        docker rm -f "$name" > /dev/null
        exit 1
    fi

    log "$name is healthy, letting the proxy pick it up"
    reload_proxy
    sleep "$DRAIN_SECONDS"

    for container in $old; do
        log "stopping $(docker inspect -f '{{.Name}}' "$container" | tr -d /) gracefully"
        docker stop --time "$STOP_TIMEOUT" "$container" > /dev/null
        archive_logs "$container"
        docker rm "$container" > /dev/null
    done
    log "done, $name serves"
}

case "$MODE" in
    deploy)
        if [[ ! "$TAG" =~ ^[0-9a-f]{40}$ ]]; then
            log "usage: deploy/deploy.sh deploy <commit sha>"
            exit 2
        fi
        live="$(live_color)"
        target="$(other_color "${live:-green}")"
        pull_release
        docker image tag "$REGISTRY/fiply-backend:$TAG" "$(local_image_of "$target")"
        start_supporting
        reload_monitoring
        switch_to "$target"
        prune_releases
        ;;
    rollback)
        live="$(live_color)"
        if [[ -z "$live" ]]; then
            log "no backend color is running, nothing to roll back from"
            exit 1
        fi
        target="$(other_color "$live")"
        if ! docker image inspect "$(local_image_of "$target")" > /dev/null 2>&1; then
            log "$(local_image_of "$target") does not exist, there is no previous release to go back to"
            exit 1
        fi
        log "rolling back from $live to $target"
        switch_to "$target"
        ;;
    *)
        log "usage: deploy/deploy.sh deploy <commit sha> | rollback"
        exit 2
        ;;
esac
