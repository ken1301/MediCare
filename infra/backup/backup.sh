#!/usr/bin/env bash
set -Eeuo pipefail
umask 077

# Creates encrypted PostgreSQL and media archives without writing plaintext
# application data to the host. Run from the repository root.

ROOT_DIR="$(cd -- "$(dirname -- "${BASH_SOURCE[0]}")/../.." && pwd)"
cd "$ROOT_DIR"

: "${BACKUP_DIR:=./backups}"
: "${BACKUP_RETENTION_DAYS:=30}"
: "${ENV_FILE:=.env}"
: "${AGE_RECIPIENT_FILE:?AGE_RECIPIENT_FILE must point to an age recipient file}"
: "${MEDIA_VOLUME_NAME:=medicare_media_data}"
: "${BACKUP_DATABASE_URL:=}"
: "${BACKUP_DATABASE_USERNAME:=}"
: "${BACKUP_DATABASE_PASSWORD_FILE:=}"
: "${BACKUP_DATABASE_NETWORK:=bridge}"
: "${BACKUP_DATABASE_REQUIRED_EXTERNAL:=false}"
: "${BACKUP_STATUS_FILE:=$BACKUP_DIR/status.env}"
: "${BACKUP_SECONDARY_DIR:=}"
: "${BACKUP_SECONDARY_REQUIRED:=false}"
: "${BACKUP_BLOB_URL_FILE:=}"
: "${BACKUP_BLOB_REQUIRED:=false}"

if [[ ! "$BACKUP_RETENTION_DAYS" =~ ^[1-9][0-9]*$ ]]; then
  echo "BACKUP_RETENTION_DAYS must be a positive decimal integer: $BACKUP_RETENTION_DAYS" >&2
  exit 1
fi

case "$BACKUP_DATABASE_REQUIRED_EXTERNAL" in
  true|false) ;;
  *) echo "BACKUP_DATABASE_REQUIRED_EXTERNAL must be true or false" >&2; exit 1 ;;
esac
if [[ "$BACKUP_DATABASE_REQUIRED_EXTERNAL" == "true" && -z "$BACKUP_DATABASE_URL" ]]; then
  echo "BACKUP_DATABASE_URL must be set when BACKUP_DATABASE_REQUIRED_EXTERNAL=true" >&2
  exit 1
fi

case "$BACKUP_SECONDARY_REQUIRED" in
  true|false) ;;
  *) echo "BACKUP_SECONDARY_REQUIRED must be true or false" >&2; exit 1 ;;
esac
if [[ "$BACKUP_SECONDARY_REQUIRED" == "true" && -z "$BACKUP_SECONDARY_DIR" && -z "$BACKUP_BLOB_URL_FILE" ]]; then
  echo "A secondary directory or required Azure Blob target must be set when BACKUP_SECONDARY_REQUIRED=true" >&2
  exit 1
fi

case "$BACKUP_BLOB_REQUIRED" in
  true|false) ;;
  *) echo "BACKUP_BLOB_REQUIRED must be true or false" >&2; exit 1 ;;
esac
if [[ "$BACKUP_BLOB_REQUIRED" == "true" && -z "$BACKUP_BLOB_URL_FILE" ]]; then
  echo "BACKUP_BLOB_URL_FILE must be set when BACKUP_BLOB_REQUIRED=true" >&2
  exit 1
fi

[[ -f "$ENV_FILE" ]] || { echo "Missing env file: $ENV_FILE" >&2; exit 1; }
[[ -s "$AGE_RECIPIENT_FILE" ]] || { echo "Missing age recipient file" >&2; exit 1; }
blob_url=""
if [[ -n "$BACKUP_BLOB_URL_FILE" ]]; then
  [[ -s "$BACKUP_BLOB_URL_FILE" ]] || { echo "Missing Azure Blob URL file" >&2; exit 1; }
  blob_url="$(tr -d '\r\n' < "$BACKUP_BLOB_URL_FILE")"
  [[ "$blob_url" =~ ^https://[^[:space:]/]+\.blob\.core\.windows\.net/[^[:space:]]+$ ]] || {
    echo "Azure Blob URL file must contain an HTTPS blob.core.windows.net container URL" >&2
    exit 1
  }
  [[ "$blob_url" != *"?"* && "$blob_url" != *"<"* && "$blob_url" != *">"* ]] || {
    echo "Azure Blob URL file must not contain a SAS query or placeholder" >&2
    exit 1
  }
fi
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
for command_name in age sha256sum docker awk realpath stat; do
  command -v "$command_name" >/dev/null || {
    echo "Required command is unavailable: $command_name" >&2
    exit 1
  }
done
if [[ -n "$BACKUP_BLOB_URL_FILE" ]]; then
  command -v azcopy >/dev/null || {
    echo "Required command is unavailable for Azure Blob backup: azcopy" >&2
    exit 1
  }
fi

if [[ -n "$BACKUP_SECONDARY_DIR" ]]; then
  primary_dir_abs="$(realpath -m -- "$BACKUP_DIR")"
  secondary_dir_abs="$(realpath -m -- "$BACKUP_SECONDARY_DIR")"
  if [[ "$primary_dir_abs" == "$secondary_dir_abs" ||
        "$secondary_dir_abs" == "$primary_dir_abs/"* ||
        "$primary_dir_abs" == "$secondary_dir_abs/"* ]]; then
    echo "BACKUP_SECONDARY_DIR must be a separate backup root" >&2
    exit 1
  fi
  mkdir -p "$BACKUP_SECONDARY_DIR"
  if [[ "$BACKUP_SECONDARY_REQUIRED" == "true" ]]; then
    mkdir -p "$BACKUP_DIR"
    primary_device="$(stat -c '%d' "$BACKUP_DIR")"
    secondary_device="$(stat -c '%d' "$BACKUP_SECONDARY_DIR")"
    if [[ "$primary_device" == "$secondary_device" ]]; then
      echo "BACKUP_SECONDARY_DIR must be mounted on a separate device" >&2
      exit 1
    fi
  fi
  chmod 700 "$BACKUP_SECONDARY_DIR"
fi

# Do not let Docker silently create a new empty volume when the configured
# media volume name is wrong or the volume has not been provisioned.
docker volume inspect "$MEDIA_VOLUME_NAME" >/dev/null 2>&1 || {
  echo "Media volume does not exist: $MEDIA_VOLUME_NAME" >&2
  exit 1
}

timestamp="$(date -u +%Y%m%dT%H%M%SZ)"
final_dir="$BACKUP_DIR/$timestamp"
staging_dir="${final_dir}.tmp"
secondary_staging_dir=""

if [[ -e "$final_dir" || -e "$staging_dir" ]]; then
  echo "Backup destination already exists" >&2
  exit 1
fi

mkdir -p "$staging_dir"
chmod 700 "$staging_dir"
mkdir -p "$(dirname -- "$BACKUP_STATUS_FILE")"

attempt_timestamp="$(date -u +%s)"
write_status() {
  local attempt_at="$1"
  local success_at="${2:-}"
  local secondary_success_at="${3:-}"
  local previous_success=0
  local previous_secondary_success=0
  local status_tmp="${BACKUP_STATUS_FILE}.tmp.$$"

  if [[ -f "$BACKUP_STATUS_FILE" ]]; then
    previous_success="$(awk -F= '$1 == "last_success_timestamp_seconds" { print $2; exit }' "$BACKUP_STATUS_FILE" 2>/dev/null || true)"
    previous_secondary_success="$(awk -F= '$1 == "last_secondary_success_timestamp_seconds" { print $2; exit }' "$BACKUP_STATUS_FILE" 2>/dev/null || true)"
    [[ "$previous_success" =~ ^[0-9]+$ ]] || previous_success=0
    [[ "$previous_secondary_success" =~ ^[0-9]+$ ]] || previous_secondary_success=0
  fi
  if [[ -z "$success_at" ]]; then
    success_at="$previous_success"
  fi
  if [[ -z "$BACKUP_SECONDARY_DIR" && -z "$BACKUP_BLOB_URL_FILE" ]]; then
    secondary_success_at=0
  elif [[ -z "$secondary_success_at" ]]; then
    secondary_success_at="$previous_secondary_success"
  fi
  [[ "$success_at" =~ ^[0-9]+$ ]] || success_at=0
  [[ "$secondary_success_at" =~ ^[0-9]+$ ]] || secondary_success_at=0

  {
    printf 'last_attempt_timestamp_seconds=%s\n' "$attempt_at"
    printf 'last_success_timestamp_seconds=%s\n' "$success_at"
    printf 'last_secondary_success_timestamp_seconds=%s\n' "$secondary_success_at"
    if [[ "$BACKUP_SECONDARY_REQUIRED" == "true" ]]; then
      printf 'secondary_required=1\n'
    else
      printf 'secondary_required=0\n'
    fi
  } > "$status_tmp"
  chmod 600 "$status_tmp"
  mv -f -- "$status_tmp" "$BACKUP_STATUS_FILE"
}

cleanup() {
  local exit_status=$?
  if (( exit_status == 0 )); then
    success_timestamp="$(date -u +%s)"
    if [[ -n "$BACKUP_SECONDARY_DIR" || -n "$BACKUP_BLOB_URL_FILE" ]]; then
      write_status "$attempt_timestamp" "$success_timestamp" "$success_timestamp" || true
    else
      write_status "$attempt_timestamp" "$success_timestamp" "0" || true
    fi
  else
    write_status "$attempt_timestamp" || true
  fi
  if [[ -d "$staging_dir" ]]; then
    rm -rf "$staging_dir"
  fi
  if [[ -n "$secondary_staging_dir" && -d "$secondary_staging_dir" ]]; then
    rm -rf "$secondary_staging_dir"
  fi
  exit "$exit_status"
}
trap cleanup EXIT

compose=(docker compose --env-file "$ENV_FILE" -f infra/compose/docker-compose.yml)
db_archive="$staging_dir/postgres.dump.age"
media_archive="$staging_dir/media.tar.age"

if [[ -n "$BACKUP_DATABASE_URL" ]]; then
  (
    export PGPASSWORD="$db_password"
    docker run --rm --network "$BACKUP_DATABASE_NETWORK" \
      --env PGPASSWORD \
      postgres:16-alpine \
      pg_dump --format=custom --no-owner --no-privileges \
        --username "$BACKUP_DATABASE_USERNAME" --dbname "$BACKUP_DATABASE_URL" \
      | age -R "$AGE_RECIPIENT_FILE" -o "$db_archive"
  )
else
  "${compose[@]}" exec -T medicare-db sh -c \
    'pg_dump --format=custom --no-owner --no-privileges --username "$POSTGRES_USER" --dbname "$POSTGRES_DB"' \
    | age -R "$AGE_RECIPIENT_FILE" -o "$db_archive"
fi

docker run --rm --network none --volume "$MEDIA_VOLUME_NAME:/source:ro" alpine:3.20 \
  tar -C /source -cf - . \
  | age -R "$AGE_RECIPIENT_FILE" -o "$media_archive"

[[ -s "$db_archive" && -s "$media_archive" ]] || {
  echo "Backup archive generation produced an empty archive" >&2
  exit 1
}

(cd "$staging_dir" && sha256sum postgres.dump.age media.tar.age > SHA256SUMS)
(cd "$staging_dir" && sha256sum --check SHA256SUMS)
chmod 600 "$db_archive" "$media_archive" "$staging_dir/SHA256SUMS"

mv "$staging_dir" "$final_dir"

if [[ -n "$BACKUP_SECONDARY_DIR" ]]; then
  secondary_final_dir="$BACKUP_SECONDARY_DIR/${timestamp}"
  secondary_staging_dir="${secondary_final_dir}.tmp"
  if [[ -e "$secondary_final_dir" || -e "$secondary_staging_dir" ]]; then
    echo "Secondary backup destination already exists" >&2
    exit 1
  fi
  mkdir -p "$secondary_staging_dir"
  chmod 700 "$secondary_staging_dir"
  cp -a "$final_dir/." "$secondary_staging_dir/"
  (cd "$secondary_staging_dir" && sha256sum --check SHA256SUMS)
  chmod 600 "$secondary_staging_dir/postgres.dump.age" \
    "$secondary_staging_dir/media.tar.age" "$secondary_staging_dir/SHA256SUMS"
  mv "$secondary_staging_dir" "$secondary_final_dir"
  secondary_staging_dir=""
  echo "Encrypted secondary backup created: $secondary_final_dir"
fi

if [[ -n "$BACKUP_BLOB_URL_FILE" ]]; then
  # Azure VM deployments use managed identity; no SAS/client secret is stored
  # in the environment or passed to AzCopy.
  export AZCOPY_AUTO_LOGIN_TYPE=MSI
  azcopy copy "$final_dir" "${blob_url%/}/$timestamp" \
    --recursive=true --overwrite=false --output-level=essential --log-level=ERROR \
    >/dev/null
  echo "Encrypted backup uploaded to the configured Azure Blob target"
fi

echo "Encrypted backup created: $final_dir"

now_sec="$(date -u +%s)"
cutoff_sec=$(( now_sec - BACKUP_RETENTION_DAYS * 86400 ))
cutoff_timestamp="$(date -u -d "@$cutoff_sec" +%Y%m%dT%H%M%SZ 2>/dev/null || date -u -r "$cutoff_sec" +%Y%m%dT%H%M%SZ 2>/dev/null || date -u -d "$BACKUP_RETENTION_DAYS days ago" +%Y%m%dT%H%M%SZ)"

prune_backups() {
  local backup_root="$1"
  local current_dir="$2"
  local root_pruned=0
  [[ -d "$backup_root" ]] || return 0
  for entry in "$backup_root"/*; do
    [[ -d "$entry" ]] || continue
    dir_name="${entry##*/}"
    [[ "$dir_name" =~ ^[0-9]{8}T[0-9]{6}Z$ ]] || continue
    [[ "$entry" == "$current_dir" || "$dir_name" == "$timestamp" ]] && continue
    if [[ "$dir_name" < "$cutoff_timestamp" ]]; then
      echo "Removed old backup: $entry" >&2
      rm -rf "$entry"
      root_pruned=$(( root_pruned + 1 ))
    fi
  done
  printf "%s\n" "$root_pruned"
}

pruned_count="$(prune_backups "$BACKUP_DIR" "$final_dir")"
if [[ -n "$BACKUP_SECONDARY_DIR" ]]; then
  secondary_pruned_count="$(prune_backups "$BACKUP_SECONDARY_DIR" "$secondary_final_dir")"
  pruned_count=$(( pruned_count + secondary_pruned_count ))
fi
if (( pruned_count > 0 )); then
  echo "Pruned $pruned_count old backup directory(ies)."
fi
