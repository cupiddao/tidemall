#!/usr/bin/env bash
set -euo pipefail

ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
ENV_FILE="$ROOT/infra/.env"

if [[ ! -f "$ENV_FILE" ]]; then
  cp "$ROOT/infra/.env.example" "$ENV_FILE"
  echo "[dev-up] created infra/.env from .env.example"
fi

# Compose values come from the shell first, then infra/.env, then defaults.
env_value() {
  local key="$1" fallback="$2" value=""
  case "$key" in
    DB_USER) value="${DB_USER:-}" ;;
    DB_NAME) value="${DB_NAME:-}" ;;
  esac
  if [[ -z "$value" ]]; then
    value="$(sed -n "s/^${key}=//p" "$ENV_FILE" | tail -n 1)"
  fi
  printf '%s' "${value:-$fallback}"
}

DB_USER_VALUE="$(env_value DB_USER tidemall)"
DB_NAME_VALUE="$(env_value DB_NAME tidemall)"
export DB_USER="$DB_USER_VALUE"
export DB_NAME="$DB_NAME_VALUE"

echo "[dev-up] starting postgres/redis/minio ..."
docker compose --env-file "$ENV_FILE" -f "$ROOT/infra/docker-compose.yml" up -d postgres redis minio

echo "[dev-up] waiting for postgres ..."
until docker compose --env-file "$ENV_FILE" -f "$ROOT/infra/docker-compose.yml" exec -T postgres pg_isready -U "$DB_USER_VALUE" -d "$DB_NAME_VALUE" >/dev/null 2>&1; do
  sleep 1
done

echo "[dev-up] ready. Run:"
echo "  mvn -f platform/pom.xml -pl apps/mall-api-mobile -am spring-boot:run"
echo "  pnpm --dir web install && pnpm --dir web dev"
