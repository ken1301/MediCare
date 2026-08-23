#!/usr/bin/env bash
set -Eeuo pipefail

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
output_dir="$BACKUP_DIR/$timestamp"
mkdir -p "$output_dir"
chmod 700 "$output_dir"

compose=(docker compose --env-file "$ENV_FILE" -f infra/compose/docker-compose.yml)
db_archive="$output_dir/postgres.dump.age"
media_archive="$output_dir/media.tar.age"

"${compose[@]}" exec -T medicare-db sh -c \
  'pg_dump --format=custom --no-owner --no-privileges --username "$POSTGRES_USER" --dbname "$POSTGRES_DB"' \
  | age -R "$AGE_RECIPIENT_FILE" -o "$db_archive"

docker run --rm --network none --volume "$MEDIA_VOLUME_NAME:/source:ro" alpine:3.20 \
  tar -C /source -cf - . \
  | age -R "$AGE_RECIPIENT_FILE" -o "$media_archive"

sha256sum "$db_archive" "$media_archive" > "$output_dir/SHA256SUMS"
chmod 600 "$db_archive" "$media_archive" "$output_dir/SHA256SUMS"

echo "Encrypted backup created: $output_dir"
