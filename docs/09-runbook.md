# 09 · 运维手册（Runbook）

## 1. Docker 部署与健康检查

部署只依赖 Dockerfile 与 `infra/docker-compose.yml`，直接使用 docker compose 命令。

```bash
# 1) 准备环境变量（首次）
cd infra
cp .env.example .env
sed -i '' "s/^JWT_SECRET=.*/JWT_SECRET=$(openssl rand -hex 32)/" .env   # Linux 用 sed -i
# 按需填写 DB_PASSWORD / BSC_RPC_URL / VITE_* 等

# 2) 构建 + 启动 + 健康检查
docker compose build
docker compose up -d
docker compose ps
curl -fsS http://localhost/api/app/v1/home >/dev/null && echo healthy

# 3) 日常运维
docker compose ps
docker compose logs -f --tail=200 api-mobile
docker compose restart api-admin
docker compose exec -T postgres pg_dump -U tidemall tidemall | gzip > ../backups/tidemall-$(date +%F).sql.gz
docker compose down          # 保留数据卷；docker compose down -v 才会删数据

# 4) 回滚应用镜像（Flyway 只前进，数据库不回滚）
PREVIOUS_TAG=2026-12-03-1 ../scripts/rollback.sh
# 或手动：TAG=2026-12-03-1 docker compose stop api-mobile api-admin api-merchant chain-indexer worker
#         TAG=2026-12-03-1 docker compose up -d api-mobile api-admin api-merchant chain-indexer worker
```

- 镜像：后端 `infra/docker/api.Dockerfile`（按 `APP` 构建，Maven 缓存挂载）、`chain-indexer.Dockerfile`、前端 `web.Dockerfile`（pnpm 缓存 + 构建期 `VITE_*`）。
- 端口：仅 Nginx 对外（`HTTP_PORT`，默认 80）；Postgres/Redis/MinIO 绑定 `127.0.0.1`，生产用防火墙或改为不发布端口。
- 域名：Nginx 按 Host 分流 `m.localhost`（移动端）/ `admin.localhost`（平台后台）/ `merchant.localhost`（商户后台），生产替换 `infra/nginx/default.conf` 的 server_name 并配置 TLS。
- 所有进程共享 `mall-migrations` 的 Flyway 历史；启动顺序由 compose healthcheck 保证。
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
