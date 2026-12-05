# 09 · 运维手册（Runbook）

## 1. Docker 部署与健康检查

生产环境使用**已有 PostgreSQL / Redis**；compose 只启动后端 API 与 MinIO，**Nginx 是已有独立服务**（不在 compose 中）。三个前端（移动端 / 平台后台 / 商户后台）由 **Cloudflare Workers** 托管。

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
curl -fsS http://127.0.0.1:8081/actuator/health  # api-mobile（其他 API 端口 8082/8083）
curl -fsS https://mall.csbot.win/api/app/v1/home # 经独立 Nginx 访问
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

### `.env` 加载规则

- 在 `infra/` 目录执行 `docker compose ...` 时，会**自动读取 `infra/.env`**（Compose 的项目目录 = 第一个 `-f` 指定的 compose 文件所在目录）。
- 从其他目录执行时也可用 `docker compose --env-file infra/.env -f infra/docker-compose.yml ...` 显式指定。
- 优先级：**Shell 环境变量 > `--env-file` > `.env`**。`infra/.env` 已在 `.gitignore` 中，不会提交。
- `.env` 只参与 Compose 的变量插值；容器里的变量来自 compose 的 `environment` 引用（本配置已全部引用）。
- 修改 `.env` 后必须 `docker compose up -d` 重建容器才会生效，`docker compose restart` **不会**重新读取。
- 必填项：`DB_PASSWORD`、`JWT_SECRET`（缺失时 Compose 会直接报错并提示），其余项有默认值。
- 查看实际生效值：`docker compose config --environment`（注意会输出敏感值，勿贴日志）。

启动优化说明：

- **不再依赖 postgres/redis 容器**：应用直连 `DB_HOST`/`REDIS_HOST`；`extra_hosts: host.docker.internal:host-gateway` 兼容 Linux 上数据库在宿主机的情况。
- **自愈启动**：外部数据库尚未就绪时，容器会因连库失败退出，`restart: unless-stopped` 会自动重试；健康检查 `start_period: 120s` 给 Flyway 首次迁移留足时间，避免被误判 unhealthy。
- **迁移串行**：`api-mobile` 先启动并执行 Flyway，`api-admin` / `api-merchant` / `worker` / `chain-indexer` 通过 `depends_on: service_healthy` 等迁移完成后再启动。
- **优雅停机**：Java 服务 `stop_grace_period: 30s`，滚动重启不截断在途请求。

端口与入口：

- **独立 Nginx 只做 API 反代**：把 `infra/nginx/api.conf` 放到现有 Nginx 的 `conf.d/`（按实际域名与证书路径修改），`/api/app/ → 127.0.0.1:8081`、`/api/admin/ → 127.0.0.1:8082`、`/api/merchant/ → 127.0.0.1:8083`。
- compose 将 API 发布到宿主机：`${API_BIND:-127.0.0.1}:8081/8082/8083`（可用 `API_MOBILE_PORT` 等覆盖）。Nginx 不在同一台机器时，把 `API_BIND` 改为 `0.0.0.0` 并加防火墙/安全组，或让 Nginx 加入同一 Docker 网络后改用服务名。
- 配置已内置 CORS + OPTIONS 预检（`Access-Control-Allow-Origin: *`，Bearer Token 无 Cookie），Cloudflare Workers 上的 SPA 可跨域直连 API；TLS 由现有 Nginx 证书提供（示例为 443 + `mall.csbot.win`）。
- 前端在 Cloudflare Workers 托管，构建时通过 `VITE_API_BASE_URL` 指向 API 域名并上传静态资源：

```bash
# 移动端（API 地址必须是浏览器可访问的 https 域名）
VITE_API_BASE_URL=https://api.example.com/api/app/v1 \
VITE_MERCHANT_CONSOLE_URL=https://merchant.example.com \
  pnpm --filter @tidemall/mobile build
cd web/apps/mobile && npx wrangler deploy   # 使用仓库内 wrangler.toml

# 平台后台
VITE_API_BASE_URL=https://api.example.com/api/admin/v1 \
  pnpm --filter @tidemall/admin build
cd web/apps/admin && npx wrangler deploy

# 商户后台
VITE_API_BASE_URL=https://api.example.com/api/merchant/v1 \
  pnpm --filter @tidemall/merchant build
cd web/apps/merchant && npx wrangler deploy
```

- 对象存储由 compose 启动（`docker.io/pgsty/silo:latest`，MinIO fork，`127.0.0.1:9000/9001`）：官方 `minio/minio` 镜像已下架，Quay 的镜像也已需要认证。也可改用 `rustfs/rustfs` 或现有 S3/OSS（只改 `MINIO_ENDPOINT`/`MINIO_ROOT_USER`/`MINIO_ROOT_PASSWORD`/`MINIO_BUCKET`）。
- `MINIO_PUBLIC_BASE_URL` 必须配置成浏览器可访问的地址（CDN/反向代理），否则前端图片加载失败。独立 Nginx 反代对象存储的示例见 `infra/nginx/minio.conf`（默认 `https://s3.csbot.win/tidemall`，也可复用 `/media/` 路径）。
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

### 3.0 compose 启动失败：端口被占用

报错特征：

```
failed to set up container networking: driver failed programming external
connectivity on endpoint tidemall-minio-1 ... bind: address already in use
```

说明宿主机端口冲突（compose 默认发布 `9000/9001`（对象存储）和 `8081/8082/8083`（API））。

```bash
# 1) 找到占用进程
sudo ss -ltnp | grep -E ':(9000|9001|8081|8082|8083)\b'
# 2) 清理上一次的容器
cd infra && docker compose down
# 3) 改端口后重启（.env）
#    MINIO_PORT=9100
#    MINIO_CONSOLE_PORT=9101
#    API_MOBILE_PORT=9081 / API_ADMIN_PORT=9082 / API_MERCHANT_PORT=9083
#    同步改 MINIO_PUBLIC_BASE_URL 和独立 Nginx api.conf 的 upstream
docker compose up -d
```

如果 9000 上本来就是已有对象存储，可直接复用：设置 `MINIO_INTERNAL_ENDPOINT`、`MINIO_PUBLIC_BASE_URL`、`MINIO_ROOT_USER/PASSWORD`、`MINIO_BUCKET`，并移出/忽略 compose 的 `minio` 服务。

### 3.0.1 api-mobile 不健康，依赖服务不启动

报错特征：

```
Container tidemall-api-admin-1  not started: condition "service_healthy" of service "api-mobile" not met
```

说明 `api-mobile` 没有变成 healthy（通常是容器退出或健康检查一直失败），其余服务按依赖顺序被跳过。

```bash
cd infra
docker compose ps -a
docker compose logs --tail=200 api-mobile
docker inspect tidemall-api-mobile-1 --format '{{json .State.Health}}'
```

按日志中的关键字处理：

| 日志关键字 | 原因 | 处理 |
| --- | --- | --- |
| `Connection refused` / `ConnectException`（5432） | 容器访问不到宿主机 PostgreSQL | PG 监听 `0.0.0.0` 或 `172.17.0.1`，`pg_hba.conf` 允许 Docker 网段；`DB_HOST` 用宿主机 IP/docker0 网关（`ip -4 addr show docker0`） |
| `Connection refused`（6379） | Redis 只绑定了 127.0.0.1 | Redis `bind 0.0.0.0`（配防火墙），`REDIS_HOST` 用宿主机 IP |
| `password authentication failed` | DB 用户/密码不对 | 核对 `.env` 的 `DB_USER/DB_PASSWORD`，用 `psql` 验证 |
| `FlywayException` / `permission denied for schema` | DB 账号无建表权限，或已有库与迁移历史不一致 | 用库 owner 账号，或给该用户授予 schema 权限；已有库需人工评估 baseline |
| `wget: not found` 或健康检查日志为空 | 镜像内健康检查命令不可用 | `docker inspect` 查看 Health.Log；必要时换成 `curl` 或移除 healthcheck |
| Redis `AUTH` / `NOAUTH` | Redis 设置了密码，但应用未配置 | 在 `api-*` 的 environment 增加 `SPRING_DATA_REDIS_PASSWORD: ${REDIS_PASSWORD}`，并设置 `REDIS_PASSWORD` |
| `JWT_SECRET` / `DB_PASSWORD` 缺失 | compose 必填变量未设置 | 在 `infra/.env` 补齐 |

从容器内验证连通性：

```bash
docker compose run --rm --entrypoint sh api-mobile \
  -c 'nc -zv "$DB_HOST" "$DB_PORT"; nc -zv "$REDIS_HOST" "$REDIS_PORT"'
```

#### 宿主机 PostgreSQL/Redis 的典型修法

`Connection to host.docker.internal:5432 refused` 表示容器能解析地址，但宿主机 PG 没有对 Docker 网络监听（或 `pg_hba` 拒绝）。宿主机上的 PG/Redis 默认只监听 `127.0.0.1`，容器通过 `host.docker.internal`（宿主机桥接地址）连不上。

```bash
# 1) 看监听地址：只有 127.0.0.1:5432 / 6379 就说明不对容器开放
sudo ss -ltnp | grep -E ':(5432|6379)\b'

# 2) PostgreSQL：允许 Docker 网段（Debian/Ubuntu 路径示例）
sudo sed -i "s/^#\?listen_addresses.*/listen_addresses = '*'/" /etc/postgresql/*/main/postgresql.conf
echo 'host all all 172.16.0.0/12 scram-sha-256' | sudo tee -a /etc/postgresql/*/main/pg_hba.conf
sudo systemctl restart postgresql
# 防火墙只放行 Docker 网段
sudo ufw allow from 172.16.0.0/12 to any port 5432 proto tcp

# 3) Redis：允许 Docker 网段（或用 requirepass + SPRING_DATA_REDIS_PASSWORD）
#    /etc/redis/redis.conf: bind 0.0.0.0 / protected-mode no
sudo systemctl restart redis

# 4) 找到 Docker 网关地址，写入 .env
ip -4 addr show docker0 | grep inet             # 常见 172.17.0.1
# 或：docker network inspect tidemall_default --format '{{range .IPAM.Config}}{{.Gateway}}{{end}}'
# .env:
#   DB_HOST=172.17.0.1
#   REDIS_HOST=172.17.0.1

# 5) 重新启动并验证
docker compose up -d
docker compose run --rm --entrypoint sh api-mobile -c 'nc -zv "$DB_HOST" 5432; nc -zv "$REDIS_HOST" 6379'
```

若 PG/Redis 在另一台机器或另一个容器网络：`DB_HOST`/`REDIS_HOST` 填那台机器的可达 IP，并确保防火墙、`pg_hba.conf`、Redis bind 都放行。

#### 方案 B：host 网络覆盖（仅 Linux，不想改 PG/Redis 监听）

仓库提供 `infra/docker-compose.hostnet.yml`：后端容器直接使用宿主机网络，连接 `127.0.0.1` 的 PG/Redis/MinIO，因此宿主机服务保持默认监听即可。

```bash
# 先确保宿主机 8081-8084 端口空闲（停掉直接运行的 Java 服务）
cd infra
docker compose -f docker-compose.yml -f docker-compose.hostnet.yml up -d

# 如 PG/Redis 不在默认端口/地址，可覆盖：
# HOSTNET_DB_HOST=127.0.0.1 HOSTNET_REDIS_HOST=127.0.0.1 \
# HOSTNET_MINIO_ENDPOINT=http://127.0.0.1:9000 \
#   docker compose -f docker-compose.yml -f docker-compose.hostnet.yml up -d
```

注意：

- host 网络下 Docker 会忽略 compose 的 `ports`（提示 `Published ports are discarded`），API 直接监听宿主机 8081/8082/8083，独立 Nginx 的 upstream 保持不变（`127.0.0.1:8081` 等）。
- MinIO 仍以容器运行并发布到 `127.0.0.1:9000`；host 网络的后端通过 `127.0.0.1:9000` 访问它（如改了 `MINIO_PORT`，同步设置 `HOSTNET_MINIO_ENDPOINT`）。
- 仅 Linux 支持；Docker Desktop（macOS/Windows）没有 host 网络。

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
