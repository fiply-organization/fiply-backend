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
        archive=$(mktemp)
        listing=$(mktemp)
        trap 'rm -f "$archive" "$listing"' EXIT
        cat > "$archive"
        tar -tf "$archive" | grep -v '/$' | LC_ALL=C sort > "$listing"
        if grep -qE '(^/|(^|/)\.\.(/|$))' "$listing"; then
            echo "ci-gate: archive paths must stay inside the target" >&2
            exit 2
        fi
        manifest="$dir/.deployed-files"
        if [[ -f "$manifest" ]]; then
            LC_ALL=C comm -23 "$manifest" "$listing" | while IFS= read -r removed; do
                rm -f -- "$dir/$removed"
            done
        fi
        tar -C "$dir" --no-same-owner -xf "$archive"
        cp "$listing" "$manifest"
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
