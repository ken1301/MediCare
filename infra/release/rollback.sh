#!/usr/bin/env bash
set -Eeuo pipefail
umask 077

ROOT_DIR="$(cd -- "$(dirname -- "${BASH_SOURCE[0]}")/../.." && pwd)"
cd "$ROOT_DIR"

: "${ENV_FILE:=.env.prod}"
: "${CONFIRM_ROLLBACK:?Set CONFIRM_ROLLBACK=YES to authorize an immutable rollback}"
: "${ROLLBACK_BACKEND_IMAGE:?ROLLBACK_BACKEND_IMAGE must be set}"
: "${ROLLBACK_AI_IMAGE:?ROLLBACK_AI_IMAGE must be set}"
: "${ROLLBACK_SCHEMA_VERSION:?Set ROLLBACK_SCHEMA_VERSION to the backend image latest Flyway version}"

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
[[ "$ROLLBACK_SCHEMA_VERSION" =~ ^[0-9]+$ ]] || {
  echo "ROLLBACK_SCHEMA_VERSION must be a non-negative integer" >&2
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

# Never roll a database back to an application artifact that cannot understand
# its current schema. The value is supplied from the signed release manifest
# for the selected backend image; the database value is read-only preflight.
schema_query="SELECT COALESCE(MAX(version::bigint), 0) FROM flyway_schema_history WHERE success = true;"
db_user="$("${compose[@]}" exec -T medicare-db printenv POSTGRES_USER | xargs)"
db_name="$("${compose[@]}" exec -T medicare-db printenv POSTGRES_DB | xargs)"
schema_version="$("${compose[@]}" exec -T medicare-db psql -U "$db_user" -d "$db_name" -tAc "$schema_query" 2>/dev/null | xargs)"
[[ "$schema_version" =~ ^[0-9]+$ ]] || {
  echo "Could not read the current Flyway schema version" >&2
  exit 1
}
if (( schema_version > ROLLBACK_SCHEMA_VERSION )); then
  echo "Rollback artifact supports Flyway V${ROLLBACK_SCHEMA_VERSION}, but the database is at V${schema_version}" >&2
  exit 1
fi

# Never rebuild, pull mutable tags, or rewrite Flyway history during rollback.
"${compose[@]}" up -d --no-build --pull never --wait medicare-backend medicare-ai
