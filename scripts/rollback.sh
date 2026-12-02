#!/usr/bin/env bash
set -euo pipefail

# Forward-only Flyway: rollback = 回退应用镜像/上一版本 tag，不自动回滚数据库。
# 使用：PREVIOUS_TAG=2026-11-02-1 ./scripts/rollback.sh
ROOT="$(cd "$(dirname "$0")/.." && pwd)"
TAG="${PREVIOUS_TAG:?set PREVIOUS_TAG to the previous image tag}"
COMPOSE="$ROOT/infra/docker-compose.yml"

echo "[rollback] stopping current backend"
docker compose -f "$COMPOSE" stop api-mobile api-admin api-merchant chain-indexer worker || true

echo "[rollback] starting previous tag $TAG"
TAG="$TAG" docker compose -f "$COMPOSE" up -d api-mobile api-admin api-merchant chain-indexer worker

echo "[rollback] waiting for health"
for i in $(seq 1 60); do
  if curl -fsS http://localhost:8081/actuator/health >/dev/null 2>&1; then
    echo "[rollback] api-mobile healthy"
    exit 0
  fi
  sleep 2
done

echo "[rollback] health check failed; keep previous containers and escalate" >&2
exit 1
