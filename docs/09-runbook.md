# 09 · 运维手册（Runbook）

## 1. Docker 部署与健康检查

生产环境使用**已有 PostgreSQL / Redis**，compose 只启动应用、前端和 MinIO，不再包含数据库/缓存容器。

```bash
# 1) 准备环境变量（首次）：DB_HOST/DB_PORT/DB_USER/DB_PASSWORD/REDIS_HOST 等
cd infra
cp .env.example .env
sed -i '' "s/^JWT_SECRET=.*/JWT_SECRET=$(openssl rand -hex 32)/" .env   # Linux 用 sed -i
# 填 DB_HOST（已在宿主机则保持 host.docker.internal）、DB_PASSWORD、BSC_RPC_URL、VITE_* 等

# 2) 构建 + 启动
docker compose build
docker compose up -d
docker compose ps

# 3) 健康检查（启动顺序：api-mobile 先跑 Flyway，其余服务等它 healthy）
curl -fsS http://127.0.0.1:8081/actuator/health   # 容器内网；如需宿主机访问请映射端口或用外部 Nginx
docker compose logs -f --tail=200 api-mobile

# 4) 日常运维
docker compose ps
docker compose restart api-admin
docker compose logs --tail=200 worker
docker compose down            # 应用容器；外部 PG/Redis 不受影响

# 5) 备份（外部数据库，在宿主机执行）
pg_dump -h "$DB_HOST" -p "${DB_PORT:-5432}" -U "$DB_USER" "$DB_NAME" \
  | gzip > "backups/tidemall-$(date +%F-%H%M).sql.gz"

# 6) 回滚应用镜像（Flyway 只前进，数据库不回滚）
PREVIOUS_TAG=2026-12-03-1 ./scripts/rollback.sh
```

启动优化说明：

- **不再依赖 postgres/redis 容器**：应用直连 `DB_HOST`/`REDIS_HOST`；`extra_hosts: host.docker.internal:host-gateway` 兼容 Linux 上数据库在宿主机的情况。
- **自愈启动**：外部数据库尚未就绪时，容器会因连库失败退出，`restart: unless-stopped` 会自动重试；健康检查 `start_period: 120s` 给 Flyway 首次迁移留足时间，避免被误判 unhealthy。
- **迁移串行**：`api-mobile` 先启动并执行 Flyway，`api-admin` / `api-merchant` / `worker` / `chain-indexer` 通过 `depends_on: service_healthy` 等迁移完成后再启动。
- **优雅停机**：Java 服务 `stop_grace_period: 30s`，滚动重启不截断在途请求。

端口与入口：

- compose 已移除 Nginx（使用宿主机/云上已有 Nginx 时）：前端与 API 仅在内网 `tidemall` 网络。需要按下面方式把端口映射到宿主机后由已有 Nginx 反代：

```yaml
# docker-compose.override.yml 示例（按需添加）
services:
  api-mobile:   { ports: ["127.0.0.1:9081:8081"] }
  api-admin:    { ports: ["127.0.0.1:9082:8082"] }
  api-merchant: { ports: ["127.0.0.1:9083:8083"] }
  web-mobile:   { ports: ["127.0.0.1:8080:80"] }
  web-admin:    { ports: ["127.0.0.1:8081:80"] }
  web-merchant: { ports: ["127.0.0.1:8082:80"] }
```

- MinIO 仍由 compose 启动（`127.0.0.1:9000`）；`MINIO_PUBLIC_BASE_URL` 必须配置成浏览器可访问的地址（CDN/反向代理），否则前端图片加载失败。
- 所有进程共享同一个数据库的 Flyway 历史；启动顺序由 compose healthcheck 保证。
- 日志带 `traceId`（`TraceIdFilter`），响应体统一 `{code,message,data,traceId}`。
- 告警关注：`/actuator/health` DOWN、支付意图 `TX_SEEN/CONFIRMING` 长时间不前进、indexer cursor 停滞、对账差异 > 0。

## 2. 开关与降级（无需回滚）

| 开关 | 默认 | 作用 |
| --- | --- | --- |
| `PAYMENT_ENABLED` | `true` | `false` 时停止创建新支付意图（`PAYMENT_UNAVAILABLE`） |
| `ORDER_ENABLED` | `true` | `false` 时停止创建新订单（`ORDER_UNAVAILABLE`） |
| `CHAIN_ENABLED` | `false` | indexer 是否轮询链上事件 |

```bash
# 只暂停支付，浏览/下单/已支付订单不受影响
PAYMENT_ENABLED=false docker compose up -d api-mobile api-admin api-merchant worker
```

## 3. 故障处理

### 3.1 链上确认延迟 / indexer 停滞
1. 查看 `chain-indexer` 日志与 `payment.indexer_cursor`。
2. 核对 `BSC_RPC_URL`、`CHAIN_CONFIRMATIONS`、合约地址。
3. 切换备用 RPC（修改 `BSC_RPC_URL` 后滚动重启 indexer）。
4. 不要手工修改订单状态；以链上事件与对账报告为准。

### 3.2 重组
- indexer 会自动回滚 `reorg-window` 并标记 intent `REORGED`。
- 订单状态不自动回退；通过 `POST /api/admin/v1/recon:run` 生成差异报告后人工冲正。

### 3.3 提现未回填
1. 确认商户已发起 `withdraw` 且交易成功。
2. 检查 `Withdrawn` 事件是否被 indexer 处理（`payment.chain_event`）。
3. 核对 `settlement.payout` 的 `payout_address + amount_minor` 是否与链上一致。

## 4. 回滚（目标 < 10 分钟）

前置：镜像按 `tidemall/<service>:<TAG>` 构建并保留上一版本 tag。

```bash
# 1) 冻结发布（可选：暂停支付）
PAYMENT_ENABLED=false docker compose up -d api-mobile api-admin api-merchant
# 2) 回退应用镜像
PREVIOUS_TAG=2026-11-02-1 ./scripts/rollback.sh
# 3) 验证
curl -fsS http://localhost:8081/actuator/health
```

- Flyway 只前进：回滚应用镜像不自动回滚数据库；如新版本已执行破坏性迁移，必须使用备份恢复或前向修复脚本。
- 回滚后执行一次 `/api/admin/v1/recon:run`，确认账本与订单无差异。

## 5. 备份与恢复

```bash
docker compose exec -T postgres pg_dump -U tidemall tidemall > backup-$(date +%F).sql
docker compose exec -T postgres psql -U tidemall -d tidemall < backup-2026-11-02.sql
```

- 每日全量备份 + WAL 归档；恢复演练每季度一次。
- MinIO 数据卷 `miniodata` 纳入备份；密钥通过 Secret 管理，不写入仓库。

## 6. 灰度发布

1. 5%：新版本只接一个实例/一组用户（Nginx 权重或独立域名），观察 30 分钟。
2. 50%：错误率、P95、支付确认、对账无异常后扩大。
3. 100%：全量切换，保留上一镜像 tag 至少 24 小时。
4. 任一阶段异常：按第 4 节回滚，并关闭 `PAYMENT_ENABLED` 防止资损扩大。
