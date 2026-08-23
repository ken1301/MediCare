#!/usr/bin/env bash
set -Eeuo pipefail
umask 077

# Creates encrypted PostgreSQL and media archives without writing plaintext
# application data to the host. Run from the repository root.

ROOT_DIR="$(cd -- "$(dirname -- "${BASH_SOURCE[0]}")/../.." && pwd)"
cd "$ROOT_DIR"

: "${BACKUP_DIR:=./backups}"
: "${ENV_FILE:=.env}"
: "${AGE_RECIPIENT_FILE:?AGE_RECIPIENT_FILE must point to an age recipient file}"
: "${MEDIA_VOLUME_NAME:=medicare_media_data}"

[[ -f "$ENV_FILE" ]] || { echo "Missing env file: $ENV_FILE" >&2; exit 1; }
[[ -s "$AGE_RECIPIENT_FILE" ]] || { echo "Missing age recipient file" >&2; exit 1; }

for command_name in age sha256sum docker; do
  command -v "$command_name" >/dev/null || {
    echo "Required command is unavailable: $command_name" >&2
    exit 1
  }
done

timestamp="$(date -u +%Y%m%dT%H%M%SZ)"
final_dir="$BACKUP_DIR/$timestamp"
staging_dir="${final_dir}.tmp"

if [[ -e "$final_dir" || -e "$staging_dir" ]]; then
  echo "Backup destination already exists" >&2
  exit 1
fi

mkdir -p "$staging_dir"
chmod 700 "$staging_dir"

cleanup() {
  if [[ -d "$staging_dir" ]]; then
    rm -rf "$staging_dir"
  fi
}
trap cleanup EXIT

compose=(docker compose --env-file "$ENV_FILE" -f infra/compose/docker-compose.yml)
db_archive="$staging_dir/postgres.dump.age"
media_archive="$staging_dir/media.tar.age"

"${compose[@]}" exec -T medicare-db sh -c \
  'pg_dump --format=custom --no-owner --no-privileges --username "$POSTGRES_USER" --dbname "$POSTGRES_DB"' \
  | age -R "$AGE_RECIPIENT_FILE" -o "$db_archive"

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

echo "Encrypted backup created: $final_dir"
