#!/usr/bin/env bash
set -Eeuo pipefail

# Provider-neutral preflight for the distributed application tier.
#
# Config-only mode is safe to run on a developer machine and validates the
# Compose contract without contacting any external provider. The default mode
# additionally runs one PostgreSQL SELECT 1 and one Redis PING through
# disposable official client containers. Credentials are passed through the
# process environment only and are never printed.

ROOT_DIR="$(cd -- "$(dirname -- "${BASH_SOURCE[0]}")/.." && pwd)"
cd "$ROOT_DIR"

usage() {
  cat >&2 <<'EOF'
Usage: scripts/verify-distributed-dependencies.sh [--config-only]

Required environment variables:
  SPRING_DATASOURCE_URL, SPRING_DATASOURCE_USERNAME, SPRING_DATASOURCE_PASSWORD
  SPRING_DATA_REDIS_HOST, SPRING_DATA_REDIS_PASSWORD
  JWT_SECRET, AI_SERVICE_TOKEN, METRICS_SCRAPE_TOKEN_FILE

Optional:
  SPRING_DATA_REDIS_PORT (default 6379)
  SPRING_DATA_REDIS_SSL_ENABLED (default true)
  DISTRIBUTED_COMPOSE_PROJECT (default medicare-distributed-preflight)
EOF
}

config_only=false
case "${1:-}" in
  --config-only) config_only=true ;;
  --help) usage; exit 0 ;;
  "") ;;
  *) usage; exit 2 ;;
esac

required_vars=(
  SPRING_DATASOURCE_URL
  SPRING_DATASOURCE_USERNAME
  SPRING_DATASOURCE_PASSWORD
  SPRING_DATA_REDIS_HOST
  SPRING_DATA_REDIS_PASSWORD
  JWT_SECRET
  AI_SERVICE_TOKEN
  METRICS_SCRAPE_TOKEN_FILE
)

for variable in "${required_vars[@]}"; do
  [[ -n "${!variable-}" ]] || {
    printf 'Required distributed deployment variable is missing: %s\n' "$variable" >&2
    exit 1
  }
done

for variable in SPRING_DATASOURCE_URL SPRING_DATASOURCE_USERNAME SPRING_DATA_REDIS_HOST JWT_SECRET AI_SERVICE_TOKEN; do
  value="${!variable}"
  [[ "$value" != *"<"* && "$value" != *">"* && "$value" != *"change-me"* && "$value" != *"placeholder"* ]] || {
    printf 'Distributed deployment variable contains a placeholder: %s\n' "$variable" >&2
    exit 1
  }
done

[[ "$SPRING_DATASOURCE_URL" =~ ^jdbc:postgresql:// ]] || {
  echo "SPRING_DATASOURCE_URL must be a jdbc:postgresql:// URL" >&2
  exit 1
}
[[ -s "$METRICS_SCRAPE_TOKEN_FILE" ]] || {
  echo "METRICS_SCRAPE_TOKEN_FILE must point to a non-empty file" >&2
  exit 1
}

command -v docker >/dev/null || {
  echo "Required command is unavailable: docker" >&2
  exit 1
}

compose=(
  docker compose
  --project-name "${DISTRIBUTED_COMPOSE_PROJECT:-medicare-distributed-preflight}"
  -f infra/compose/docker-compose.distributed.yml
)
"${compose[@]}" config --quiet

if $config_only; then
  echo "Distributed deployment config preflight passed"
  exit 0
fi

database_url="${SPRING_DATASOURCE_URL#jdbc:}"
docker run --rm \
  -e "PGPASSWORD=$SPRING_DATASOURCE_PASSWORD" \
  postgres:16-alpine \
  psql "$database_url" \
    -U "$SPRING_DATASOURCE_USERNAME" \
    -v ON_ERROR_STOP=1 \
    -Atqc 'select 1' >/dev/null

redis_args=(redis-cli --raw -h "$SPRING_DATA_REDIS_HOST" -p "${SPRING_DATA_REDIS_PORT:-6379}" ping)
case "${SPRING_DATA_REDIS_SSL_ENABLED:-true}" in
  true) redis_args+=(--tls) ;;
  false) ;;
  *) echo "SPRING_DATA_REDIS_SSL_ENABLED must be true or false" >&2; exit 1 ;;
esac
redis_response="$(docker run --rm \
  -e "REDISCLI_AUTH=$SPRING_DATA_REDIS_PASSWORD" \
  redis:7-alpine \
  "${redis_args[@]}" 2>&1)"
[[ "$redis_response" == "PONG" ]] || {
  echo "Redis dependency smoke returned an unexpected response" >&2
  exit 1
}

echo "Distributed PostgreSQL and Redis dependency smoke passed"
