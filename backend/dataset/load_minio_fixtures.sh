#!/usr/bin/env bash
set -euo pipefail

# Configure an mc alias first, e.g.:
# mc alias set local http://localhost:9000 "$MINIO_ROOT_USER" "$MINIO_ROOT_PASSWORD"
# Then run this script. MINIO_TARGET defaults to local/skillproof-media.
MINIO_TARGET="${MINIO_TARGET:-local/skillproof-media}"

command -v mc >/dev/null 2>&1 || { echo "MinIO client 'mc' is required" >&2; exit 1; }
[[ -d "object_fixtures/seed/available" ]] || { echo "Run from the package root; object_fixtures/seed/available is missing" >&2; exit 1; }

mc mb --ignore-existing "$MINIO_TARGET"
mc cp --recursive object_fixtures/seed/ "$MINIO_TARGET/seed/"
echo "Uploaded available demo objects to $MINIO_TARGET/seed/available/"
