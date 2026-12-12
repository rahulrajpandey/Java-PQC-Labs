#!/usr/bin/env bash
set -euo pipefail

script_dir=$(cd -- "$(dirname -- "${BASH_SOURCE[0]}")" && pwd)
repo_root=$(cd -- "$script_dir/../.." && pwd)
compose_project=settlesafe-ch08

cleanup() {
  local result=$?
  trap - EXIT

  if [[ $result -ne 0 ]]; then
    docker compose --project-name "$compose_project" --project-directory "$repo_root" \
      logs --no-color --tail=100 >&2 || true
  fi

  docker compose --project-name "$compose_project" --project-directory "$repo_root" \
    down --volumes --remove-orphans || true
  exit "$result"
}

trap cleanup EXIT

docker compose --project-name "$compose_project" --project-directory "$repo_root" \
  run --build --rm ch08 "$@"
