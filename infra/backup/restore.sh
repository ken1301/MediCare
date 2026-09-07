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
: "${MEDIA_OWNER_UID:=65532}"
: "${MEDIA_OWNER_GID:=65532}"
# Release operations contract: RPO <= 15 minutes and RTO <= 4 hours.
: "${MAX_RPO_SECONDS:=900}"
: "${MAX_RTO_SECONDS:=14400}"

: "${BACKUP_DATABASE_URL:=}"
: "${BACKUP_DATABASE_USERNAME:=}"
: "${BACKUP_DATABASE_PASSWORD_FILE:=}"
: "${BACKUP_DATABASE_NETWORK:=bridge}"
: "${MANAGE_APPLICATION_SERVICES:=true}"
# Set false for an isolated external-database restore drill. Production restores
# keep application stop/restart protection enabled by default.
case "$MANAGE_APPLICATION_SERVICES" in
  true|false) ;;
  *) echo "MANAGE_APPLICATION_SERVICES must be true or false" >&2; exit 1 ;;
esac

validate_external_database_config() {
  [[ "$BACKUP_DATABASE_URL" =~ ^postgres(ql)?:// ]] || {
    echo "BACKUP_DATABASE_URL must be a PostgreSQL URI" >&2
    exit 1
  }
  : "${BACKUP_DATABASE_USERNAME:?BACKUP_DATABASE_USERNAME must be set when BACKUP_DATABASE_URL is used}"
  : "${BACKUP_DATABASE_PASSWORD_FILE:?BACKUP_DATABASE_PASSWORD_FILE must be set when BACKUP_DATABASE_URL is used}"
  [[ -s "$BACKUP_DATABASE_PASSWORD_FILE" ]] || {
    echo "Missing external database password file" >&2
    exit 1
  }
  db_password="$(tr -d '\r\n' < "$BACKUP_DATABASE_PASSWORD_FILE")"
  [[ -n "$db_password" ]] || {
    echo "External database password file is empty" >&2
    exit 1
  }
}

if [[ -n "$BACKUP_DATABASE_URL" ]]; then
  validate_external_database_config
fi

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

for var_name in MAX_RPO_SECONDS MAX_RTO_SECONDS MEDIA_OWNER_UID MEDIA_OWNER_GID; do
  var_value="${!var_name}"
  [[ "$var_value" =~ ^[1-9][0-9]*$ ]] || {
    echo "$var_name must be a positive decimal integer: $var_value" >&2
    exit 1
  }
done

backup_dir_name="$(basename -- "$BACKUP_DIR")"
if [[ "$backup_dir_name" =~ ^([0-9]{4})([0-9]{2})([0-9]{2})T([0-9]{2})([0-9]{2})([0-9]{2})Z$ ]]; then
  backup_iso="${BASH_REMATCH[1]}-${BASH_REMATCH[2]}-${BASH_REMATCH[3]}T${BASH_REMATCH[4]}:${BASH_REMATCH[5]}:${BASH_REMATCH[6]}Z"
  backup_created_at="$(date -u -d "$backup_iso" +%s 2>/dev/null || date -u -j -f "%Y%m%dT%H%M%SZ" "$backup_dir_name" +%s 2>/dev/null)" || {
    echo "Invalid backup directory timestamp format" >&2
    exit 1
  }
else
  echo "Invalid backup directory timestamp format" >&2
  exit 1
fi
started_at="$(date +%s)"
backup_age_sec=$(( started_at - backup_created_at ))
if (( backup_age_sec < 0 )); then
  echo "Backup directory timestamp is in the future" >&2
  exit 1
fi
if (( backup_age_sec > MAX_RPO_SECONDS )); then
  echo "RESTORE_DRILL_METRICS status=RPO_EXCEEDED rpo_age_sec=$backup_age_sec max_rpo_sec=$MAX_RPO_SECONDS" >&2
  exit 1
fi

for command_name in age sha256sum docker; do
  command -v "$command_name" >/dev/null || {
    echo "Required command is unavailable: $command_name" >&2
    exit 1
  }
done

docker volume inspect "$MEDIA_VOLUME_NAME" >/dev/null 2>&1 || {
  echo "Media volume does not exist: $MEDIA_VOLUME_NAME" >&2
  exit 1
}

(cd "$BACKUP_DIR" && sha256sum --check SHA256SUMS)

compose=(docker compose --env-file "$ENV_FILE" -f infra/compose/docker-compose.yml)
restore_volume="medicare_restore_$(date -u +%Y%m%d%H%M%S)_$$"
apps_stopped=false
restore_succeeded=false
exit_code=0
backend_was_running=false
ai_was_running=false

service_is_running() {
  [[ "$(docker inspect -f '{{.State.Running}}' "$1" 2>/dev/null || true)" == "true" ]]
}

cleanup_restore() {
  if [[ "$restore_succeeded" == "true" ]]; then
    local restart_failed=0
    if [[ "$apps_stopped" == "true" && "$backend_was_running" == "true" ]] && ! "${compose[@]}" start medicare-backend >/dev/null; then
      restart_failed=1
    fi
    if [[ "$apps_stopped" == "true" && "$ai_was_running" == "true" ]] && ! "${compose[@]}" start medicare-ai >/dev/null; then
      restart_failed=1
    fi

    finished_at="$(date +%s)"
    rto_elapsed_sec=$(( finished_at - started_at ))
    status=SUCCESS
    exit_code=0
    if (( restart_failed )); then
      status=RESTART_FAILED
      exit_code=1
      echo "Restore completed but an application service could not be restarted; deployment remains partially stopped." >&2
    elif (( rto_elapsed_sec > MAX_RTO_SECONDS )); then
      status=RTO_EXCEEDED
      exit_code=1
    fi
    echo "RESTORE_DRILL_METRICS status=$status rpo_age_sec=$backup_age_sec max_rpo_sec=$MAX_RPO_SECONDS rto_elapsed_sec=$rto_elapsed_sec max_rto_sec=$MAX_RTO_SECONDS"
  elif [[ "$apps_stopped" == "true" ]]; then
    echo "Restore failed; application services remain stopped for operator review." >&2
  fi

  docker volume rm "$restore_volume" >/dev/null 2>&1 || true
  if (( exit_code != 0 )); then
    exit "$exit_code"
  fi
}
trap cleanup_restore EXIT

if [[ -z "$BACKUP_DATABASE_URL" ]]; then
  service_is_running medicare-db || {
    echo "medicare-db must be running before restore" >&2
    exit 1
  }
fi
if [[ "$MANAGE_APPLICATION_SERVICES" == "true" ]]; then
  backend_was_running="$(service_is_running medicare-backend && echo true || echo false)"
  ai_was_running="$(service_is_running medicare-ai && echo true || echo false)"
fi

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
  sh -c 'set -eu
    test -s /restore/postgres.dump
    test -s /restore/media.tar
    tar -tf /restore/media.tar >/dev/null
    if tar -tvf /restore/media.tar | cut -c1 | grep -qvE "[-d]"; then
      echo "Unsafe media archive entry type" >&2
      exit 1
    fi
    tar -tf /restore/media.tar | while IFS= read -r entry; do
      case "$entry" in
        ""|/*|..|../*|*/..|*/../*)
          echo "Unsafe media archive path: $entry" >&2
          exit 1
          ;;
      esac
    done'
docker run --rm --network none --volume "$restore_volume:/restore:ro" postgres:16-alpine \
  pg_restore --list /restore/postgres.dump >/dev/null

if [[ "$backend_was_running" == "true" || "$ai_was_running" == "true" ]]; then
  "${compose[@]}" stop medicare-backend medicare-ai >/dev/null
  apps_stopped=true
fi

# The staged dump has already passed decryption and format validation.
if [[ -n "$BACKUP_DATABASE_URL" ]]; then
  (
    export PGPASSWORD="$db_password"
    docker run --rm --network "$BACKUP_DATABASE_NETWORK" \
      --env PGPASSWORD \
      --volume "$restore_volume:/restore:ro" \
      postgres:16-alpine \
      pg_restore --clean --if-exists --no-owner --no-privileges \
        --username "$BACKUP_DATABASE_USERNAME" --dbname "$BACKUP_DATABASE_URL" \
        /restore/postgres.dump
  )
else
  docker run --rm --network none --interactive --volume "$restore_volume:/restore:ro" alpine:3.20 \
    sh -c 'cat /restore/postgres.dump' \
    | "${compose[@]}" exec -T medicare-db sh -c \
      'pg_restore --clean --if-exists --no-owner --no-privileges --username "$POSTGRES_USER" --dbname "$POSTGRES_DB"'
fi

# Extract into a staging directory inside the media volume. Existing media is
# removed only after the full tar has been validated and extracted successfully.
docker run --rm --network none \
  --env MEDIA_OWNER_UID="$MEDIA_OWNER_UID" \
  --env MEDIA_OWNER_GID="$MEDIA_OWNER_GID" \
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
    rm -rf "$stage"
    chown -R "$MEDIA_OWNER_UID:$MEDIA_OWNER_GID" /target'

restore_succeeded=true
