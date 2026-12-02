#!/usr/bin/env bash
set -euo pipefail

ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
MOBILE_URL="${MOBILE_API_URL:-http://localhost:8081}"
ADMIN_URL="${ADMIN_API_URL:-http://localhost:8082}"
MERCHANT_URL="${MERCHANT_API_URL:-http://localhost:8083}"

for pair in "$MOBILE_URL:app" "$ADMIN_URL:admin" "$MERCHANT_URL:merchant"; do
  base="${pair%:*}"
  name="${pair##*:}"
  curl -fsS "$base/v3/api-docs" -o "$ROOT/openapi/$name.json"
  echo "[export-openapi] $base/v3/api-docs -> openapi/$name.json"
done

if [[ "${SKIP_TYPES:-false}" != "true" ]]; then
  pnpm --dir "$ROOT/web" gen:api
fi
