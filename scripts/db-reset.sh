#!/usr/bin/env bash
# DESTRUCTIVE: drops the local database volume and recreates it.
set -euo pipefail

ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
read -r -p "Drop local Postgres volume and lose all data? [y/N] " answer
if [[ "${answer:-}" != "y" ]]; then
  echo "aborted"
  exit 1
fi

docker compose -f "$ROOT/infra/docker-compose.yml" rm -sf postgres
docker volume rm tidemall_pgdata >/dev/null 2>&1 || true
docker compose -f "$ROOT/infra/docker-compose.yml" up -d postgres
echo "postgres recreated; Flyway will migrate on next app start"
