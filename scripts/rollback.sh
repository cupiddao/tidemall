#!/usr/bin/env bash
set -euo pipefail

# 回滚应用镜像到上一个 TAG（Flyway 只前进：不自动回滚数据库）。
# 使用：PREVIOUS_TAG=2026-12-03-1 ./scripts/rollback.sh
# 可选：PROD=true （叠加 infra/docker-compose.prod.yml）
ROOT="$(cd "$(dirname "$0")/.." && pwd)"
exec "$ROOT/scripts/deploy.sh" rollback
