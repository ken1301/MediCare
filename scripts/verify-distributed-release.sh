#!/usr/bin/env bash
set -Eeuo pipefail
umask 077

# Provider-neutral release preflight for the full distributed edge:
# Backend, AI, external PostgreSQL/Redis, and the HTTPS proxy. This script is
# deliberately config-only; it never starts, stops, pulls, or migrates a
# service. Use verify-distributed-dependencies.sh separately for opt-in
# disposable client smoke tests.

ROOT_DIR="$(cd -- "$(dirname -- "${BASH_SOURCE[0]}")/.." && pwd)"
cd "$ROOT_DIR"

usage() {
  cat >&2 <<'EOF'
Usage: scripts/verify-distributed-release.sh [--config-only]

Required environment variables:
  SPRING_DATASOURCE_URL, SPRING_DATASOURCE_USERNAME, SPRING_DATASOURCE_PASSWORD
  SPRING_DATA_REDIS_HOST, SPRING_DATA_REDIS_PASSWORD
  JWT_SECRET, AI_SERVICE_TOKEN, METRICS_SCRAPE_TOKEN_FILE
  MEDICARE_API_DOMAIN, TLS_CONTACT_EMAIL
  ROLLBACK_BACKEND_IMAGE, ROLLBACK_AI_IMAGE, PROXY_IMAGE

Optional:
  ENV_FILE (an ignored deployment env file)
  DISTRIBUTED_COMPOSE_PROJECT (default medicare-distributed-release-preflight)
EOF
}

case "${1:-}" in
  ""|--config-only) ;;
  --help) usage; exit 0 ;;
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
  MEDICARE_API_DOMAIN
  TLS_CONTACT_EMAIL
  ROLLBACK_BACKEND_IMAGE
  ROLLBACK_AI_IMAGE
  PROXY_IMAGE
)

for variable in "${required_vars[@]}"; do
  [[ -n "${!variable-}" ]] || {
    printf 'Required distributed release variable is missing: %s\n' "$variable" >&2
    exit 1
  }
done

for variable in SPRING_DATASOURCE_URL SPRING_DATASOURCE_USERNAME SPRING_DATA_REDIS_HOST JWT_SECRET AI_SERVICE_TOKEN MEDICARE_API_DOMAIN TLS_CONTACT_EMAIL; do
  value="${!variable}"
  [[ "$value" != *"<"* && "$value" != *">"* && "$value" != *"change-me"* && "$value" != *"placeholder"* ]] || {
    printf 'Distributed release variable contains a placeholder: %s\n' "$variable" >&2
    exit 1
  }
done

[[ "$SPRING_DATASOURCE_URL" =~ ^jdbc:postgresql:// ]] || {
  echo "SPRING_DATASOURCE_URL must be a jdbc:postgresql:// URL" >&2
  exit 1
}
[[ "$TLS_CONTACT_EMAIL" =~ ^[^[:space:]@]+@[^[:space:]@]+$ ]] || {
  echo "TLS_CONTACT_EMAIL must be an email address" >&2
  exit 1
}
[[ "$MEDICARE_API_DOMAIN" != */* && "$MEDICARE_API_DOMAIN" != *" "* ]] || {
  echo "MEDICARE_API_DOMAIN must be a host or Caddy address without a path" >&2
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
immutable_image "$PROXY_IMAGE" || {
  echo "PROXY_IMAGE must use an immutable @sha256 digest" >&2
  exit 1
}

command -v docker >/dev/null || {
  echo "Required command is unavailable: docker" >&2
  exit 1
}

compose=(
  docker compose
  --project-name "${DISTRIBUTED_COMPOSE_PROJECT:-medicare-distributed-release-preflight}"
  -f infra/compose/docker-compose.distributed.yml
  -f infra/compose/docker-compose.proxy.yml
  -f infra/compose/docker-compose.release.yml
  -f infra/compose/docker-compose.proxy.release.yml
)
if [[ -n "${ENV_FILE:-}" ]]; then
  [[ -f "$ENV_FILE" ]] || { echo "Missing ENV_FILE: $ENV_FILE" >&2; exit 1; }
  compose=(docker compose --env-file "$ENV_FILE" "${compose[@]:2}")
fi

# The only side effect is Compose's read-only configuration merge/validation.
"${compose[@]}" config --quiet
echo "Distributed release config preflight passed"
