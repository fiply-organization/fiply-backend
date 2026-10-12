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
        exec deploy/deploy.sh
        ;;
    *)
        echo "ci-gate: action must be receive or deploy" >&2
        exit 2
        ;;
esac
