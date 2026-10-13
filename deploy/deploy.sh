#!/usr/bin/env bash
set -euo pipefail

cd "$(dirname "$0")/.."

SERVICE="${DEPLOY_SERVICE:-backend}"
HEALTH_TIMEOUT="${DEPLOY_HEALTH_TIMEOUT:-240}"
DRAIN_SECONDS="${DEPLOY_DRAIN_SECONDS:-5}"
STOP_TIMEOUT="${DEPLOY_STOP_TIMEOUT:-45}"
MODE="${1:-deploy}"

log() {
    printf '%s deploy: %s\n' "$(date -u +%Y-%m-%dT%H:%M:%SZ)" "$*"
}

running_ids() {
    docker compose ps -q "$SERVICE"
}

wait_healthy() {
    local id="$1"
    local waited=0
    while (( waited < HEALTH_TIMEOUT )); do
        local state health
        state="$(docker inspect -f '{{.State.Status}}' "$id")"
        health="$(docker inspect -f '{{if .State.Health}}{{.State.Health.Status}}{{else}}none{{end}}' "$id")"
        if [[ "$state" != "running" ]]; then
            log "new container stopped with state $state"
            return 1
        fi
        if [[ "$health" == "healthy" ]]; then
            return 0
        fi
        if [[ "$health" == "unhealthy" ]]; then
            log "new container reported unhealthy"
            return 1
        fi
        sleep 2
        waited=$(( waited + 2 ))
    done
    log "new container was not healthy after ${HEALTH_TIMEOUT}s"
    return 1
}

image_of() {
    docker compose config --images | grep -E -- "-${SERVICE}(:latest)?$" | head -n 1 | sed 's/:latest$//'
}

proxy_sees_current_files() {
    docker compose exec -T proxy cat /etc/caddy/Caddyfile | cmp -s - deploy/Caddyfile || return 1
    if [[ -f deploy/Caddyfile.edge ]] && docker compose exec -T proxy test -f /etc/caddy/sites/edge.caddy; then
        docker compose exec -T proxy cat /etc/caddy/sites/edge.caddy | cmp -s - deploy/Caddyfile.edge || return 1
    fi
}

reload_proxy() {
    if [[ -z "$(docker compose ps -q proxy 2>/dev/null)" ]]; then
        return 0
    fi
    if proxy_sees_current_files; then
        log "reloading the proxy configuration"
        docker compose exec -T proxy caddy reload --config /etc/caddy/Caddyfile --adapter caddyfile
    else
        log "the proxy still holds the replaced Caddyfile, recreating it"
        docker compose up -d --no-deps --force-recreate proxy
    fi
}

image="$(image_of)"

case "$MODE" in
    deploy)
        if docker image inspect "$image:latest" > /dev/null 2>&1; then
            docker image tag "$image:latest" "$image:previous"
        fi
        log "building images"
        docker compose build
        ;;
    rollback)
        if ! docker image inspect "$image:previous" > /dev/null 2>&1; then
            log "no previous image of $image to roll back to"
            exit 1
        fi
        log "rolling $image back to the previous build"
        docker image tag "$image:latest" "$image:failed"
        docker image tag "$image:previous" "$image:latest"
        ;;
    *)
        log "usage: deploy/deploy.sh [deploy|rollback]"
        exit 2
        ;;
esac

supporting="$(docker compose config --services | grep -vx "$SERVICE" | grep -vx proxy || true)"
if [[ -n "$supporting" ]]; then
    log "bringing up supporting services: $(echo "$supporting" | tr '\n' ' ')"
    docker compose up -d --no-deps $supporting
fi

old="$(running_ids)"
if [[ -z "$old" ]]; then
    log "no $SERVICE running yet, starting the first one"
    docker compose up -d --no-deps "$SERVICE"
    first="$(running_ids | head -n 1)"
    wait_healthy "$first"
    reload_proxy
    log "done"
    exit 0
fi

count="$(echo "$old" | wc -l)"
log "starting a new $SERVICE next to the $count running"
docker compose up -d --no-deps --no-recreate --scale "$SERVICE=$(( count + 1 ))" "$SERVICE"
new="$(running_ids | grep -vxF "$old" || true)"
if [[ -z "$new" ]]; then
    log "compose did not start a new container"
    exit 1
fi

if ! wait_healthy "$new"; then
    docker logs --tail 80 "$new" || true
    log "removing the new container, the old one keeps serving"
    docker rm -f "$new" > /dev/null
    if [[ "$MODE" == deploy ]] && docker image inspect "$image:previous" > /dev/null 2>&1; then
        log "pointing $image:latest back at the image still serving"
        docker image tag "$image:latest" "$image:failed"
        docker image tag "$image:previous" "$image:latest"
    fi
    exit 1
fi

log "new $SERVICE is healthy, letting the proxy pick it up"
reload_proxy
sleep "$DRAIN_SECONDS"

for id in $old; do
    log "stopping the old $SERVICE ${id:0:12} gracefully"
    docker stop --time "$STOP_TIMEOUT" "$id" > /dev/null
    docker rm "$id" > /dev/null
done

log "done, $SERVICE now runs $(docker inspect -f '{{.Config.Image}}' "$new") in ${new:0:12}"
