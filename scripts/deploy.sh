#!/usr/bin/env bash
# 一键部署脚本（Docker / Dockerfile / Docker Compose）
#
#   ./scripts/deploy.sh check                 # 校验 docker、compose 与环境变量
#   ./scripts/deploy.sh build [--no-cache]    # 构建镜像（自动生成/复用 TAG）
#   ./scripts/deploy.sh up                    # 构建 + 启动 + 等待健康检查
#   ./scripts/deploy.sh start                 # 仅用现有镜像启动（不重建）
#   ./scripts/deploy.sh down [--volumes]      # 停止并移除容器（--volumes 会删数据卷，慎用）
#   ./scripts/deploy.sh restart [service]     # 重启并等待健康检查
#   ./scripts/deploy.sh ps                    # 查看容器状态
#   ./scripts/deploy.sh logs [service]        # 跟踪日志（默认全部服务）
#   ./scripts/deploy.sh health                # 访问入口健康检查
#   ./scripts/deploy.sh backup                # pg_dump 备份到 backups/
#   ./scripts/deploy.sh rollback              # 回滚应用镜像（需 PREVIOUS_TAG=...）
#   ./scripts/deploy.sh config                # 打印最终 compose 配置
#
# 常用环境变量：
#   ENV_FILE=infra/.env   PROD=true   TAG=2026-12-04-1   HTTP_PORT=80
#   --prod 会叠加 infra/docker-compose.prod.yml（资源限制）
set -euo pipefail

ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
ENV_FILE="${ENV_FILE:-$ROOT/infra/.env}"
COMPOSE_BASE="$ROOT/infra/docker-compose.yml"
COMPOSE_PROD="$ROOT/infra/docker-compose.prod.yml"
TAG_FILE="$ROOT/infra/.deploy-tag"
BACKUP_DIR="$ROOT/backups"
APP_SERVICES=(api-mobile api-admin api-merchant chain-indexer worker)

COMMAND="${1:-help}"
shift || true

PROD="${PROD:-false}"
NO_CACHE=false
TAG_OVERRIDE=""
VOLUMES=false
SERVICES=()

while [[ $# -gt 0 ]]; do
  case "$1" in
    --prod) PROD=true ;;
    --no-cache) NO_CACHE=true ;;
    --volumes) VOLUMES=true ;;
    --tag) TAG_OVERRIDE="${2:?--tag 需要参数}"; shift ;;
    --tag=*) TAG_OVERRIDE="${1#--tag=}" ;;
    *) SERVICES+=("$1") ;;
  esac
  shift
done

log() { printf '[deploy] %s\n' "$*"; }
die() { printf '[deploy] ERROR: %s\n' "$*" >&2; exit 1; }

need_docker() {
  command -v docker >/dev/null 2>&1 || die "未检测到 docker，请先安装 Docker Engine/Desktop"
  docker compose version >/dev/null 2>&1 || die "需要 Docker Compose v2（docker compose）"
}

load_env() {
  [[ -f "$ENV_FILE" ]] || die "缺少 $ENV_FILE，请先执行：cp infra/.env.example infra/.env 并填写密钥"
  set -a
  # shellcheck disable=SC1090
  source "$ENV_FILE"
  set +a
}

validate_env() {
  [[ -n "${JWT_SECRET:-}" ]] || die "JWT_SECRET 未设置（需 >= 32 字节，可用 openssl rand -hex 32 生成）"
  [[ ${#JWT_SECRET} -ge 32 ]] || die "JWT_SECRET 至少需要 32 字节"
  [[ -n "${DB_PASSWORD:-}" ]] || die "DB_PASSWORD 未设置"
  if [[ "$PROD" == "true" && "${DB_PASSWORD}" == "change-me-in-production" ]]; then
    die "生产模式禁止使用默认 DB_PASSWORD，请修改 $ENV_FILE"
  fi
  if [[ "${CHAIN_ENABLED:-false}" == "true" && -z "${BSC_RPC_URL:-}" ]]; then
    die "CHAIN_ENABLED=true 时必须配置 BSC_RPC_URL"
  fi
}

compose() {
  local files=(-f "$COMPOSE_BASE")
  if [[ "$PROD" == "true" ]]; then
    files+=(-f "$COMPOSE_PROD")
  fi
  docker compose --env-file "$ENV_FILE" "${files[@]}" "$@"
}

# 构建/启动使用的 TAG：--tag > 环境变量 TAG > .deploy-tag > 时间戳
resolve_tag() {
  if [[ -n "$TAG_OVERRIDE" ]]; then
    TAG="$TAG_OVERRIDE"
  elif [[ -n "${TAG:-}" ]]; then
    : # 沿用环境变量
  elif [[ -f "$TAG_FILE" ]]; then
    TAG="$(cat "$TAG_FILE")"
  else
    TAG="$(date +%Y%m%d-%H%M%S)"
  fi
  export TAG
}

save_tag() { printf '%s\n' "$TAG" > "$TAG_FILE"; }

public_base() { printf 'http://127.0.0.1:%s' "${HTTP_PORT:-80}"; }

wait_health() {
  local base tries code
  base="$(public_base)"
  tries="${HEALTH_TRIES:-90}"
  log "等待服务健康（$base/api/app/v1/home）..."
  for ((i = 1; i <= tries; i++)); do
    code="$(curl -s -o /dev/null -w '%{http_code}' "$base/api/app/v1/home" 2>/dev/null || true)"
    if [[ "$code" == "200" ]]; then
      log "健康检查通过：$base"
      return 0
    fi
    sleep 2
  done
  compose ps >&2 || true
  compose logs --tail=60 >&2 || true
  die "健康检查失败（最后状态码：${code:-000}）"
}

cmd_check() {
  need_docker
  load_env
  validate_env
  compose config -q
  resolve_tag
  log "环境检查通过（PROD=$PROD，TAG=$TAG）"
}

cmd_build() {
  need_docker
  load_env
  validate_env
  resolve_tag
  local args=(build)
  [[ "$NO_CACHE" == "true" ]] && args+=(--no-cache)
  log "构建镜像 TAG=$TAG（PROD=$PROD）"
  compose "${args[@]}" "${SERVICES[@]}"
  save_tag
  log "构建完成，TAG=$TAG 已记录到 $TAG_FILE"
}

cmd_start() {
  need_docker
  load_env
  validate_env
  resolve_tag
  log "启动容器 TAG=$TAG（PROD=$PROD）"
  compose up -d --remove-orphans "${SERVICES[@]}"
  wait_health
}

cmd_up() {
  cmd_build
  cmd_start
}

cmd_down() {
  need_docker
  load_env
  if [[ "$VOLUMES" == "true" ]]; then
    log "停止并删除容器与数据卷（postgres/redis/minio 数据会丢失）"
    compose down --volumes --remove-orphans
  else
    log "停止并移除容器（保留数据卷）"
    compose down --remove-orphans
  fi
}

cmd_restart() {
  need_docker
  load_env
  validate_env
  resolve_tag
  compose restart "${SERVICES[@]}"
  wait_health
}

cmd_ps() {
  need_docker
  load_env
  compose ps
}

cmd_logs() {
  need_docker
  load_env
  local tail="${TAIL:-200}"
  compose logs --tail="$tail" -f "${SERVICES[@]}"
}

cmd_health() {
  load_env
  local base
  base="$(public_base)"
  printf '%-34s %s\n' "移动端首页" "$(curl -s -o /dev/null -w '%{http_code}' "$base/" || true)"
  printf '%-34s %s\n' "移动端接口 /api/app" "$(curl -s -o /dev/null -w '%{http_code}' "$base/api/app/v1/home" || true)"
  printf '%-34s %s\n' "平台后台（Host admin.localhost）" "$(curl -s -o /dev/null -w '%{http_code}' -H 'Host: admin.localhost' "$base/" || true)"
  printf '%-34s %s\n' "平台接口 /api/admin" "$(curl -s -o /dev/null -w '%{http_code}' -H 'Host: admin.localhost' "$base/api/admin/v1/system/admins" || true)"
  printf '%-34s %s\n' "商户后台（Host merchant.localhost）" "$(curl -s -o /dev/null -w '%{http_code}' -H 'Host: merchant.localhost' "$base/" || true)"
  if [[ "${CHAIN_ENABLED:-false}" == "true" ]]; then
    log "chain-indexer 已启用，请另查 docker compose logs chain-indexer"
  fi
}

cmd_backup() {
  need_docker
  load_env
  mkdir -p "$BACKUP_DIR"
  local file
  file="$BACKUP_DIR/tidemall-$(date +%Y%m%d-%H%M%S).sql.gz"
  log "备份数据库到 $file"
  compose exec -T postgres pg_dump -U "${DB_USER:-tidemall}" "${DB_NAME:-tidemall}" | gzip > "$file"
  log "备份完成：$(du -h "$file" | cut -f1)"
  ls -1t "$BACKUP_DIR"/tidemall-*.sql.gz 2>/dev/null | tail -n +8 | while read -r old; do
    [[ -n "$old" ]] && rm -f "$old"
  done
}

cmd_rollback() {
  need_docker
  load_env
  validate_env
  [[ -n "${PREVIOUS_TAG:-}" ]] || die "请指定 PREVIOUS_TAG，例如：PREVIOUS_TAG=2026-12-03-1 ./scripts/deploy.sh rollback"
  log "回滚应用镜像到 TAG=$PREVIOUS_TAG（数据库只前进不回滚）"
  compose stop "${APP_SERVICES[@]}"
  TAG="$PREVIOUS_TAG"
  export TAG
  compose up -d --remove-orphans "${APP_SERVICES[@]}"
  save_tag
  wait_health
  log "回滚完成，如需恢复请重新部署新 TAG"
}

cmd_config() {
  need_docker
  load_env
  compose config
}

usage() {
  cat <<'EOF'
用法: scripts/deploy.sh <command> [--prod] [--tag TAG|--tag=TAG] [--no-cache] [--volumes] [service...]

命令:
  check       校验 docker / compose v2 / 环境变量
  build       构建镜像（自动生成或复用 TAG，写入 infra/.deploy-tag）
  start       用当前镜像启动并等待健康检查
  up          build + start
  down        停止并移除容器（--volumes 同时删除数据卷）
  restart     重启服务并等待健康检查
  ps          查看容器状态
  logs        跟踪日志（TAIL=500 调整行数）
  health      访问入口健康检查
  backup      备份 Postgres 到 backups/（保留最近 7 份）
  rollback    回滚应用镜像（需 PREVIOUS_TAG=...）
  config      打印最终 compose 配置

环境变量: ENV_FILE=infra/.env  PROD=true  TAG=  HTTP_PORT=80  HEALTH_TRIES=90
EOF
}

case "$COMMAND" in
  check) cmd_check ;;
  build) cmd_build ;;
  start) cmd_start ;;
  up) cmd_up ;;
  down) cmd_down ;;
  restart) cmd_restart ;;
  ps) cmd_ps ;;
  logs) cmd_logs ;;
  health) cmd_health ;;
  backup) cmd_backup ;;
  rollback) cmd_rollback ;;
  config) cmd_config ;;
  help | -h | --help) usage ;;
  *) usage; die "未知命令：$COMMAND" ;;
esac
