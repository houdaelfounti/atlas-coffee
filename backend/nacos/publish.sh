#!/usr/bin/env bash
# Publishes every backend/nacos/*.yaml file to Nacos Config as dataId <file name>, group DEFAULT_GROUP.
# Run once after `docker compose up -d` (Nacos keeps it in its volume), or again to reset a file
# to the version in git. Usage: backend/nacos/publish.sh [nacos-address], default localhost:8848.
set -euo pipefail

NACOS="${1:-localhost:8848}"
DIR="$(cd "$(dirname "$0")" && pwd)"

for file in "$DIR"/*.yaml; do
  data_id="$(basename "$file")"
  answer="$(curl -sS -X POST "http://$NACOS/nacos/v1/cs/configs" \
    --data-urlencode "dataId=$data_id" \
    --data-urlencode "group=DEFAULT_GROUP" \
    --data-urlencode "type=yaml" \
    --data-urlencode "content@$file")"
  if [ "$answer" = "true" ]; then
    echo "Published $data_id"
  else
    echo "Failed to publish $data_id: $answer" >&2
    exit 1
  fi
done
