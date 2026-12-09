# TideMall · 潮汐集市

积分兑换商城（移动端 H5 + 平台后台），商品仅支持积分兑换，账号密码登录。

> 本仓库包含：架构与数据模型设计、模块化后端骨架（Java 25 / Spring Boot）、三端前端骨架（React）、
> BSC 收款合约（Foundry）、Docker 部署编排，以及 **13 个可直接放入 VS Code 的自定义 Agent 定义文件**。

## 技术选型

| 层 | 选型 |
| --- | --- |
| 后端 | Java 25、Spring Boot 3.5、Spring Modulith（模块化单体）、Spring Data JPA、Flyway |
| 前端 | React 19 + TypeScript + Vite、Ant Design 5（PC）、Tailwind 4（移动端） |
| 数据库 | PostgreSQL 16（每个模块一个 schema）、Redis 7（缓存 / 分布式锁 / nonce / 限流） |
| 对象存储 | S3 兼容自托管（pgsty/silo，MinIO fork；或外部 OSS/S3） |
| 合约 | Solidity 0.8.24 + Foundry + OpenZeppelin 5 |
| 部署 | Docker Compose（开发/单机）、Nginx、GitHub Actions；生产可平滑迁移 K8s |
| 架构 | Modular Monolith（按领域分模块，3 个 BFF + 2 个后台进程独立部署，共享领域模块与库） |

## 目录导航

```
open-mall/
├── .github/            # ← 直接放入 VS Code 生效：agents / instructions / prompts / skills / CI
├── docs/               # 架构、目录、数据模型、支付与鉴权、UI 规范、Agent 分工、开发计划
├── platform/           # Java 后端（Maven 多模块）
├── web/                # React 前端（pnpm workspace）
├── infra/              # docker-compose、Nginx、监控配置
└── scripts/            # 本地开发脚本
```

先读这三份，其它按需：

1. [架构总览](./docs/01-architecture.md)
2. [项目结构](./docs/02-project-structure.md)
3. [Agent 分工](./docs/06-agent-plan.md) ／ [开发计划](./docs/07-roadmap.md)

## 快速开始

### Docker 部署

```bash
cd infra
cp .env.example .env
sed -i '' "s/^JWT_SECRET=.*/JWT_SECRET=$(openssl rand -hex 32)/" .env   # Linux 用 sed -i
# 生产已有 PostgreSQL / Redis：填写 DB_HOST / REDIS_HOST（默认 127.0.0.1，host 网络）
docker compose build
docker compose up -d
docker compose ps
```

compose 启动后端 API 与 MinIO（Nginx 使用已有独立服务）；数据库/缓存使用已有的 PostgreSQL / Redis；后端容器使用 host 网络直连本机 127.0.0.1（Linux 生产部署）；`api-mobile` 先执行 Flyway，其它服务等它 healthy 后再启动（外部库未就绪时容器自动重启重试）。三个前端由 **Cloudflare Workers** 托管（各应用已有 `wrangler.toml`）；独立 Nginx 用 `infra/nginx/api.conf` 反代 `/api/*`（含 CORS），备份/回滚见 [运维手册](./docs/09-runbook.md)。

### 本地开发（不用 Docker）

```bash
# 1) 基础设施：对象存储（pgsty/silo）由 compose 启动；PostgreSQL / Redis 使用本机已有实例
cd infra && cp .env.example .env
# 必须设置强随机 JWT_SECRET（至少 32 字节），示例文件不再提供默认值
sed -i '' "s/^JWT_SECRET=.*/JWT_SECRET=$(openssl rand -hex 32)/" .env
# Linux 用: sed -i "s/^JWT_SECRET=.*/JWT_SECRET=$(openssl rand -hex 32)/" .env
docker compose up -d minio
# 本机没有 PG/Redis 时，先自行启动（brew services start postgresql@17 / redis 等）

# 2) 后端（首次会自动执行 Flyway 迁移）
mvn -f platform/pom.xml -pl apps/mall-api-mobile -am spring-boot:run

# 移动端 dev server 会把 /api 代理到 http://localhost:8081，先启动 mall-api-mobile

# 5) 合约（BSC 测试网）
cd contracts && forge test && forge script script/Deploy.s.sol --rpc-url $BSC_TESTNET_RPC --broadcast
```

> 所有进程通过 `mall-migrations` 依赖共享同一份 Flyway 历史；新增模块时记得把它加入该聚合模块，否则 worker/indexer 会因缺少迁移而启动失败。

## 回归与契约

```bash
mvn -f platform/pom.xml verify                 # 单元 + 架构边界 + Testcontainers（本机无 Docker 自动跳过）
pnpm --dir web lint && pnpm --dir web test && pnpm --dir web build
pnpm --dir web test:e2e                        # 需先启动 808x 后端
forge test --root contracts
./scripts/export-openapi.sh                    # 导出 openapi/*.json 并生成前端类型
k6 run scripts/load/k6-smoke.js                # 查询压测（BASE_URL 可覆盖）
```

## 使用 Agent（VS Code）

打开本仓库为工作区 → Copilot Chat → Agent 选择器：

| 场景 | Agent |
| --- | --- |
| 需求拆解、跨模块决策、排期 | `tech-lead` |
| 商品/账号/积分模块 | `backend-core` |
| 订单/积分支付 | `order-payment` |
| 迁移脚本与查询优化 | `data-engineer` |
| 移动端 DApp | `mobile-app` |
| 平台后台 | `console-admin` |
| Docker / CI / 监控 | `devops` |
| 测试与验收 | `qa-engineer` |
| 安全评审（只读） | `security-auditor` |
| 文档 / OpenAPI / 运维手册 | `docs-writer` |

## 当前仓库状态

- ✅ 设计文档、Agent/Instruction/Prompt/Skill 全量可用
- ✅ `marketing` 后端 M5 主链路：首页 Banner/楼层 CMS、秒杀场次与秒杀价、优惠券领取/校验/核销
- ✅ 账号密码注册/登录（v2.0）：`identity.credential` + BCrypt + 失败锁定；移动端「登录/注册」页与平台后台账号登录
- ✅ 系统设置前端账号管理（v2.0）：分页查询移动端账号、冻结/启用、重置密码与强制改密
- ✅ 后台账号管理与强制改密（v2.0）：系统设置内新建/重置后台账号、强制下次登录改密，登录后拦截到改密页
- ✅ CSV 导出中文化（v2.0）：后台所有导出改为中文列名/中文文件名，UTF-8 BOM + CRLF 兼容 Excel
- ✅ 平台管理员 MFA（v2.0）：TOTP 两步验证 + 一次性恢复码；登录需动态码，开启后吊销旧会话
- ✅ 平台自营商品发布与订单管理（v2.0）：后台直接发布商品并上架、按积分展示价格；订单查询/售后仲裁
- ✅ 积分产出（v2.0）：兑换后按本金每 10 天产出积分、最多 180 天，月化率后台可调、调整后下一期生效
- ✅ 首页积分好物（v2.0）：首页直接展示积分商品并支持原地兑换（数量 + 支付密码）
- ✅ 用户端积分订单（v2.0）：个人中心「积分订单」页展示累计兑换与每笔兑换明细（商品/份数/积分/状态/时间）
- ✅ 用户端团队明细（v2.0）：积分页可查看全部层级下级的兑换记录与团队人数
- ✅ 积分商品封面上传（v2.0）：复用 MinIO 对象存储（≤2MB，PNG/JPEG/WebP/GIF），商品保存返回 URL；历史 base64 封面兼容
- ✅ 积分商品编辑与逻辑删除（v2.0）：后台可编辑在售商品，删除只置 `deleted_at`，数据库不做物理删除
- ✅ 积分多份兑换（v2.0）：一次可兑 1–99 份，按份扣积分/库存，每人限兑按累计份数校验
- ✅ 积分消费支付密码（v2.0）：6 位数字、BCrypt、连续 5 次失败锁定；个人中心「支付密码」设置/修改，兑换前强制校验
- ✅ 合约参考实现与 Foundry 测试（11 passed）；Anvil 本地真实支付闭环
- ✅ 质量门禁：Testcontainers 冒烟、Playwright 核心链路、OpenAPI 快照与类型生成
- 🚧 测试网真实支付/退款验收、预发 300 TPS 与灰度演练（需外部环境）

> 首次部署注册需要邀请码：可先在 `infra/.env` 设置 `INITIAL_INVITE_CODE`（如 `INIT2026`），用该码注册首批用户后清空。
