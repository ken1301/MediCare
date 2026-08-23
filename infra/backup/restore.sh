#!/usr/bin/env bash
set -Eeuo pipefail
umask 077

# Destructive restore for a previously verified backup. The explicit
# confirmation prevents an accidental restore against the active database.

ROOT_DIR="$(cd -- "$(dirname -- "${BASH_SOURCE[0]}")/../.." && pwd)"
cd "$ROOT_DIR"

: "${BACKUP_DIR:?BACKUP_DIR must point to one backup directory}"
: "${ENV_FILE:=.env}"
: "${AGE_IDENTITY_FILE:?AGE_IDENTITY_FILE must point to an age identity file}"
: "${MEDIA_VOLUME_NAME:=medicare_media_data}"

[[ "${CONFIRM_RESTORE:-}" == "YES" ]] || {
  echo "Set CONFIRM_RESTORE=YES to authorize a destructive restore" >&2
  exit 1
}
[[ -f "$ENV_FILE" ]] || { echo "Missing env file: $ENV_FILE" >&2; exit 1; }
[[ -s "$AGE_IDENTITY_FILE" ]] || { echo "Missing age identity file" >&2; exit 1; }
[[ -f "$BACKUP_DIR/postgres.dump.age" && -f "$BACKUP_DIR/media.tar.age" ]] || {
  echo "Backup directory is incomplete" >&2
  exit 1
}
[[ -f "$BACKUP_DIR/SHA256SUMS" ]] || { echo "Missing SHA256SUMS" >&2; exit 1; }

for command_name in age sha256sum docker; do
  command -v "$command_name" >/dev/null || {
    echo "Required command is unavailable: $command_name" >&2
    exit 1
  }
done

(cd "$BACKUP_DIR" && sha256sum --check SHA256SUMS)

compose=(docker compose --env-file "$ENV_FILE" -f infra/compose/docker-compose.yml)
started_at="$(date +%s)"
restart_services() {
  "${compose[@]}" start medicare-backend medicare-ai >/dev/null 2>&1 || true
}
trap restart_services EXIT

"${compose[@]}" stop medicare-backend medicare-ai >/dev/null

age --decrypt --identity "$AGE_IDENTITY_FILE" "$BACKUP_DIR/postgres.dump.age" \
  | "${compose[@]}" exec -T medicare-db sh -c \
    'pg_restore --clean --if-exists --no-owner --no-privileges --username "$POSTGRES_USER" --dbname "$POSTGRES_DB"'

age --decrypt --identity "$AGE_IDENTITY_FILE" "$BACKUP_DIR/media.tar.age" \
  | docker run --rm --network none --interactive --volume "$MEDIA_VOLUME_NAME:/target" alpine:3.20 \
    sh -c 'find /target -mindepth 1 -maxdepth 1 -exec rm -rf -- {} +; tar -C /target -xf -'

finished_at="$(date +%s)"
echo "Restore completed and application services were restarted in $((finished_at - started_at)) seconds."
