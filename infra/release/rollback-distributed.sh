#!/usr/bin/env bash
set -Eeuo pipefail
umask 077

# Rollback contract for the distributed application tier. PostgreSQL and Redis
# are external services, so schema inspection uses a disposable PostgreSQL
# client instead of assuming a local database service exists.

ROOT_DIR="$(cd -- "$(dirname -- "${BASH_SOURCE[0]}")/../.." && pwd)"
cd "$ROOT_DIR"

: "${CONFIRM_ROLLBACK:?Set CONFIRM_ROLLBACK=YES to authorize an immutable rollback}"
: "${ROLLBACK_BACKEND_IMAGE:?ROLLBACK_BACKEND_IMAGE must be set}"
: "${ROLLBACK_AI_IMAGE:?ROLLBACK_AI_IMAGE must be set}"
: "${ROLLBACK_PROXY_IMAGE:?ROLLBACK_PROXY_IMAGE must be set}"
: "${ROLLBACK_SCHEMA_VERSION:?Set ROLLBACK_SCHEMA_VERSION to the backend image latest Flyway version}"
: "${SPRING_DATASOURCE_URL:?SPRING_DATASOURCE_URL must be set}"
: "${SPRING_DATASOURCE_USERNAME:?SPRING_DATASOURCE_USERNAME must be set}"
: "${SPRING_DATASOURCE_PASSWORD:?SPRING_DATASOURCE_PASSWORD must be set}"
: "${METRICS_SCRAPE_TOKEN_FILE:?METRICS_SCRAPE_TOKEN_FILE must be set}"

[[ "$CONFIRM_ROLLBACK" == "YES" ]] || {
  echo "Set CONFIRM_ROLLBACK=YES to authorize an immutable rollback" >&2
  exit 1
}
command -v docker >/dev/null || {
  echo "Required command is unavailable: docker" >&2
  exit 1
}
[[ -s "$METRICS_SCRAPE_TOKEN_FILE" ]] || {
  echo "METRICS_SCRAPE_TOKEN_FILE must point to a non-empty file" >&2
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
immutable_image "$ROLLBACK_PROXY_IMAGE" || {
  echo "ROLLBACK_PROXY_IMAGE must use an immutable @sha256 digest" >&2
  exit 1
}
[[ "$ROLLBACK_SCHEMA_VERSION" =~ ^[0-9]+$ ]] || {
  echo "ROLLBACK_SCHEMA_VERSION must be a non-negative integer" >&2
  exit 1
}

database_url="${SPRING_DATASOURCE_URL#jdbc:}"
[[ "$database_url" =~ ^postgres(ql)?:// ]] || {
  echo "SPRING_DATASOURCE_URL must be a PostgreSQL JDBC URL" >&2
  exit 1
}

export PROXY_IMAGE="$ROLLBACK_PROXY_IMAGE"

compose=(
  docker compose
  --project-name "${DISTRIBUTED_COMPOSE_PROJECT:-medicare-distributed-release}"
  -f infra/compose/docker-compose.distributed.yml
  -f infra/compose/docker-compose.proxy.yml
  -f infra/compose/docker-compose.release.yml
  -f infra/compose/docker-compose.proxy.release.yml
)
if [[ -n "${ENV_FILE:-}" ]]; then
  [[ -f "$ENV_FILE" ]] || { echo "Missing ENV_FILE: $ENV_FILE" >&2; exit 1; }
  compose=(docker compose --env-file "$ENV_FILE" "${compose[@]:2}")
fi

# Validate the merged release contract before touching running services.
"${compose[@]}" config --quiet

schema_query="SELECT COALESCE(MAX(version::bigint), 0) FROM flyway_schema_history WHERE success = true;"
schema_version="$(docker run --rm \
  -e "PGPASSWORD=$SPRING_DATASOURCE_PASSWORD" \
  postgres:16-alpine \
  psql "$database_url" \
    -U "$SPRING_DATASOURCE_USERNAME" \
    -v ON_ERROR_STOP=1 \
    -tAc "$schema_query" | xargs)"
[[ "$schema_version" =~ ^[0-9]+$ ]] || {
  echo "Could not read the current Flyway schema version" >&2
  exit 1
}
if (( schema_version > ROLLBACK_SCHEMA_VERSION )); then
  echo "Rollback artifact supports Flyway V${ROLLBACK_SCHEMA_VERSION}, but the database is at V${schema_version}" >&2
  exit 1
fi

if [[ "${1:-}" == "--preflight-only" ]]; then
  echo "Distributed rollback preflight passed schema_version=$schema_version rollback_schema_version=$ROLLBACK_SCHEMA_VERSION"
  exit 0
fi
if [[ "${1:-}" != "" ]]; then
  echo "Usage: $0 [--preflight-only]" >&2
  exit 2
fi

export ROLLBACK_BACKEND_IMAGE ROLLBACK_AI_IMAGE
# Never rebuild, pull mutable tags, or rewrite Flyway history during rollback.
"${compose[@]}" up -d --no-build --pull never --wait medicare-backend medicare-ai medicare-proxy
