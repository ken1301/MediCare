#!/usr/bin/env bash
set -Eeuo pipefail

structural_only=false
if [[ "${1:-}" == "--structural-only" ]]; then
  structural_only=true
elif [[ $# -gt 0 ]]; then
  echo "Usage: $0 [--structural-only]" >&2
  exit 2
fi

required_vars=(
  METRICS_SCRAPE_TOKEN_FILE
  GRAFANA_ADMIN_PASSWORD_FILE
  ALERTMANAGER_WEBHOOK_URL_FILE
)

for variable in "${required_vars[@]}"; do
  path="${!variable-}"
  if [[ -z "$path" || ! -f "$path" || ! -s "$path" ]]; then
    printf 'Monitoring secret file is missing or empty: %s\n' "$variable" >&2
    exit 1
  fi
done

if $structural_only; then
  exit 0
fi

for variable in "${required_vars[@]}"; do
  value="$(tr -d '\r\n' < "${!variable}")"
  if [[ -z "$value" ||
        "$value" == *"change-me"* ||
        "$value" == *"placeholder"* ||
        "$value" == *"example.invalid"* ]]; then
    printf 'Monitoring secret contains a forbidden placeholder: %s\n' "$variable" >&2
    exit 1
  fi
done

webhook="$(tr -d '\r\n' < "$ALERTMANAGER_WEBHOOK_URL_FILE")"
if [[ ! "$webhook" =~ ^https?://[^[:space:]]+$ ]]; then
  echo "Alertmanager webhook secret must contain one valid HTTP(S) URL" >&2
  exit 1
fi

echo "Monitoring secret preflight passed"
