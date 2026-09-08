#!/usr/bin/env bash
set -Eeuo pipefail
umask 077

ROOT_DIR="$(cd -- "$(dirname -- "${BASH_SOURCE[0]}")/../.." && pwd)"
cd "$ROOT_DIR"

: "${ENV_FILE:=.env.prod}"
: "${CONFIRM_ROLLBACK:?Set CONFIRM_ROLLBACK=YES to authorize an immutable rollback}"
: "${ROLLBACK_BACKEND_IMAGE:?ROLLBACK_BACKEND_IMAGE must be set}"
: "${ROLLBACK_AI_IMAGE:?ROLLBACK_AI_IMAGE must be set}"

[[ "$CONFIRM_ROLLBACK" == "YES" ]] || {
  echo "Set CONFIRM_ROLLBACK=YES to authorize an immutable rollback" >&2
  exit 1
}
[[ -f "$ENV_FILE" ]] || {
  echo "Missing environment file: $ENV_FILE" >&2
  exit 1
}
command -v docker >/dev/null || {
  echo "Required command is unavailable: docker" >&2
  exit 1
}

immutable_image() {
  [[ "$1" =~ ^[^[:space:]@]+@sha256:[0-9a-f]{64}$ ]]
}

immutable_image "$ROLLBACK_BACKEND_IMAGE" || {
  echo "ROLLBACK_BACKEND_IMAGE must use an immutable @sha256 digest" >&2
  exit 1
}
immutable_image "$ROLLBACK_AI_IMAGE" || {
  echo "ROLLBACK_AI_IMAGE must use an immutable @sha256 digest" >&2
  exit 1
}

export ROLLBACK_BACKEND_IMAGE ROLLBACK_AI_IMAGE
compose=(
  docker compose
  --env-file "$ENV_FILE"
  -f infra/compose/docker-compose.yml
  -f infra/compose/docker-compose.release.yml
)

# Validate the merged release contract before touching running services.
"${compose[@]}" config --quiet >/dev/null

# Never rebuild, pull mutable tags, or rewrite Flyway history during rollback.
"${compose[@]}" up -d --no-build --pull never --wait medicare-backend medicare-ai