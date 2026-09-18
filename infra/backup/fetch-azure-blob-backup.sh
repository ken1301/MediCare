#!/usr/bin/env bash
set -Eeuo pipefail
umask 077

# Fetches one encrypted backup from Azure Blob into a local restore directory.
# Decryption and destructive restore remain explicit responsibilities of
# restore.sh. Azure VM deployments authenticate AzCopy with managed identity.

: "${BACKUP_BLOB_URL_FILE:?BACKUP_BLOB_URL_FILE must point to the Blob container URL file}"
: "${BACKUP_TIMESTAMP:?BACKUP_TIMESTAMP must be a UTC backup directory timestamp}"
: "${BACKUP_DIR:?BACKUP_DIR must be the new local restore directory}"
: "${CONFIRM_BACKUP_FETCH:?Set CONFIRM_BACKUP_FETCH=YES to fetch an encrypted backup}"

[[ "$CONFIRM_BACKUP_FETCH" == "YES" ]] || {
  echo "Set CONFIRM_BACKUP_FETCH=YES to authorize the backup fetch" >&2
  exit 1
}
[[ "$BACKUP_TIMESTAMP" =~ ^[0-9]{8}T[0-9]{6}Z$ ]] || {
  echo "BACKUP_TIMESTAMP must match YYYYMMDDThhmmssZ" >&2
  exit 1
}
[[ -s "$BACKUP_BLOB_URL_FILE" ]] || {
  echo "Missing Azure Blob URL file" >&2
  exit 1
}
blob_url="$(tr -d '\r\n' < "$BACKUP_BLOB_URL_FILE")"
[[ "$blob_url" =~ ^https://[^[:space:]/]+\.blob\.core\.windows\.net/[^[:space:]]+$ ]] || {
  echo "Azure Blob URL file must contain an HTTPS blob.core.windows.net container URL" >&2
  exit 1
}
[[ "$blob_url" != *"?"* && "$blob_url" != *"<"* && "$blob_url" != *">"* ]] || {
  echo "Azure Blob URL file must not contain a SAS query or placeholder" >&2
  exit 1
}
[[ ! -e "$BACKUP_DIR" ]] || {
  echo "BACKUP_DIR already exists; refusing to overwrite a restore input" >&2
  exit 1
}

command -v azcopy >/dev/null || {
  echo "Required command is unavailable for Azure Blob restore fetch: azcopy" >&2
  exit 1
}
command -v sha256sum >/dev/null || {
  echo "Required command is unavailable: sha256sum" >&2
  exit 1
}

parent_dir="$(dirname -- "$BACKUP_DIR")"
staging_dir="${BACKUP_DIR}.tmp.$$"
mkdir -p "$parent_dir"
mkdir "$staging_dir"
cleanup() {
  local exit_status=$?
  if [[ -d "$staging_dir" ]]; then
    rm -rf "$staging_dir"
  fi
  exit "$exit_status"
}
trap cleanup EXIT

export AZCOPY_AUTO_LOGIN_TYPE=MSI
for artifact in postgres.dump.age media.tar.age SHA256SUMS; do
  azcopy copy "${blob_url%/}/$BACKUP_TIMESTAMP/$artifact" "$staging_dir/$artifact" \
    --overwrite=false --output-level=essential --log-level=ERROR \
    >/dev/null
done

(cd "$staging_dir" && sha256sum --check SHA256SUMS)
mv "$staging_dir" "$BACKUP_DIR"
echo "Encrypted backup fetched to $BACKUP_DIR"
