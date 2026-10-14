#!/usr/bin/env bash
set -euo pipefail

read -r action target release extra <<< "${SSH_ORIGINAL_COMMAND:-}"

if [[ -n "${extra:-}" ]]; then
    echo "ci-gate: unexpected arguments" >&2
    exit 2
fi

if [[ "${action:-}" == deploy ]]; then
    if [[ ! "${release:-}" =~ ^[0-9a-f]{40}$ ]]; then
        echo "ci-gate: deploy needs the full commit sha of the release" >&2
        exit 2
    fi
elif [[ -n "${release:-}" ]]; then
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
                parent="$(dirname -- "$removed")"
                if [[ "$parent" != . ]]; then
                    (cd "$dir" && rmdir -p --ignore-fail-on-non-empty -- "$parent" 2> /dev/null || true)
                fi
            done
        fi
        tar -C "$dir" --no-same-owner -xf "$archive"
        cp "$listing" "$manifest"
        ;;
    deploy)
        cd "$dir"
        if [[ "$target" == prod ]]; then
            BACKUP_COMPOSE_PROJECT=fiply-prod deploy/backup-postgres.sh < /dev/null
        fi
        exec deploy/deploy.sh deploy "$release"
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
