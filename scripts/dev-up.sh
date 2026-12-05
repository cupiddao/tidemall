#!/usr/bin/env bash
set -euo pipefail

ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
ENV_FILE="$ROOT/infra/.env"

if [[ ! -f "$ENV_FILE" ]]; then
  cp "$ROOT/infra/.env.example" "$ENV_FILE"
  echo "[dev-up] created infra/.env from .env.example"
fi

echo "[dev-up] starting minio ..."
docker compose --env-file "$ENV_FILE" -f "$ROOT/infra/docker-compose.yml" up -d minio

echo "[dev-up] PostgreSQL / Redis 使用已有实例（地址取自 infra/.env 的 DB_HOST*/REDIS_HOST*，未配置时按 application.yml 默认 localhost）"
echo "[dev-up] ready. Run:"
echo "  mvn -f platform/pom.xml -pl apps/mall-api-mobile -am spring-boot:run"
echo "  pnpm --dir web install && pnpm --dir web dev"
