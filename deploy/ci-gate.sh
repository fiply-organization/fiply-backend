#!/usr/bin/env bash
set -euo pipefail

read -r action target extra <<< "${SSH_ORIGINAL_COMMAND:-}"

if [[ -n "${extra:-}" ]]; then
    echo "ci-gate: unexpected arguments" >&2
    exit 2
fi

case "${target:-}" in
    dev|prod) ;;
    *)
        echo "ci-gate: target must be dev or prod" >&2
        exit 2
        ;;
esac

dir="/srv/fiply-$target"

case "${action:-}" in
    receive)
        exec tar -C "$dir" --no-same-owner -xf -
        ;;
    deploy)
        cd "$dir"
        if [[ "$target" == prod ]]; then
            BACKUP_COMPOSE_PROJECT=fiply-prod deploy/backup-postgres.sh
        fi
        exec deploy/deploy.sh
        ;;
    rollback)
        cd "$dir"
        exec deploy/deploy.sh rollback
        ;;
    *)
        echo "ci-gate: action must be receive, deploy or rollback" >&2
        exit 2
        ;;
esac
