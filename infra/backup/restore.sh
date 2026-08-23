#!/usr/bin/env bash
set -Eeuo pipefail
umask 077

# Destructive restore for a previously verified backup. The explicit
# confirmation prevents an accidental restore against the active database.
#
# Encrypted archives are decrypted into a temporary Docker volume first. The
# target database and media volume are not changed until both payloads pass
# integrity and format validation.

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
restore_volume="medicare_restore_$(date -u +%Y%m%d%H%M%S)_$$"
apps_stopped=false
restore_succeeded=false
backend_was_running=false
ai_was_running=false

service_is_running() {
  [[ "$(docker inspect -f '{{.State.Running}}' "$1" 2>/dev/null || true)" == "true" ]]
}

cleanup_restore() {
  if [[ "$restore_succeeded" == "true" && "$apps_stopped" == "true" ]]; then
    local restart_failed=0
    if [[ "$backend_was_running" == "true" ]] && ! "${compose[@]}" start medicare-backend >/dev/null; then
      restart_failed=1
    fi
    if [[ "$ai_was_running" == "true" ]] && ! "${compose[@]}" start medicare-ai >/dev/null; then
      restart_failed=1
    fi
    if (( restart_failed )); then
      echo "Restore completed but an application service could not be restarted; deployment remains partially stopped." >&2
    else
      finished_at="$(date +%s)"
      echo "Restore completed and originally running application services were restarted in $((finished_at - started_at)) seconds."
    fi
  elif [[ "$apps_stopped" == "true" ]]; then
    echo "Restore failed; application services remain stopped for operator review." >&2
  fi

  docker volume rm "$restore_volume" >/dev/null 2>&1 || true
}
trap cleanup_restore EXIT

service_is_running medicare-db || {
  echo "medicare-db must be running before restore" >&2
  exit 1
}
backend_was_running="$(service_is_running medicare-backend && echo true || echo false)"
ai_was_running="$(service_is_running medicare-ai && echo true || echo false)"

docker volume create "$restore_volume" >/dev/null

# Decrypt into the isolated Docker volume. With pipefail, a decryption failure
# aborts before any application data is stopped or deleted.
age --decrypt --identity "$AGE_IDENTITY_FILE" "$BACKUP_DIR/postgres.dump.age" \
  | docker run --rm --network none --interactive --volume "$restore_volume:/restore" alpine:3.20 \
    sh -c 'cat > /restore/postgres.dump'

age --decrypt --identity "$AGE_IDENTITY_FILE" "$BACKUP_DIR/media.tar.age" \
  | docker run --rm --network none --interactive --volume "$restore_volume:/restore" alpine:3.20 \
    sh -c 'cat > /restore/media.tar'

# Validate both decrypted payloads before stopping application services.
docker run --rm --network none --volume "$restore_volume:/restore:ro" alpine:3.20 \
  sh -c 'set -eu; test -s /restore/postgres.dump; test -s /restore/media.tar; tar -tf /restore/media.tar >/dev/null'

docker run --rm --network none --volume "$restore_volume:/restore:ro" postgres:16-alpine \
  pg_restore --list /restore/postgres.dump >/dev/null

if [[ "$backend_was_running" == "true" || "$ai_was_running" == "true" ]]; then
  "${compose[@]}" stop medicare-backend medicare-ai >/dev/null
  apps_stopped=true
fi

# The staged dump has already passed decryption and format validation.
docker run --rm --network none --interactive --volume "$restore_volume:/restore:ro" alpine:3.20 \
  sh -c 'cat /restore/postgres.dump' \
  | "${compose[@]}" exec -T medicare-db sh -c \
    'pg_restore --clean --if-exists --no-owner --no-privileges --username "$POSTGRES_USER" --dbname "$POSTGRES_DB"'

# Extract into a staging directory inside the media volume. Existing media is
# removed only after the full tar has been validated and extracted successfully.
docker run --rm --network none \
  --volume "$restore_volume:/restore:ro" \
  --volume "$MEDIA_VOLUME_NAME:/target" \
  alpine:3.20 \
  sh -c 'set -eu
    stage=/target/.restore-staging
    rm -rf "$stage"
    mkdir "$stage"
    cleanup() { rm -rf "$stage"; }
    trap cleanup EXIT
    tar -C "$stage" -xf /restore/media.tar
    for entry in /target/* /target/.[!.]* /target/..?*; do
      [ -e "$entry" ] || continue
      [ "$entry" = "$stage" ] && continue
      rm -rf "$entry"
    done
    find "$stage" -mindepth 1 -maxdepth 1 -exec mv {} /target/ \;
    trap - EXIT
    rm -rf "$stage"'

restore_succeeded=true
