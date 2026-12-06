# TideMall · 潮汐集市

B2C + C2C 开放式商城（移动端 DApp + 平台后台 + 商户后台），**USDT（BSC/BEP-20）计价与支付**，钱包签名登录。

> 本仓库包含：架构与数据模型设计、模块化后端骨架（Java 25 / Spring Boot）、三端前端骨架（React）、
> BSC 收款合约（Foundry）、Docker 部署编排，以及 **13 个可直接放入 VS Code 的自定义 Agent 定义文件**。

## 技术选型

| 层 | 选型 |
| --- | --- |
| 后端 | Java 25、Spring Boot 3.5、Spring Modulith（模块化单体）、Spring Data JPA、Flyway |
| 前端 | React 19 + TypeScript + Vite、Ant Design 5（PC）、Tailwind 4（移动端）、wagmi + viem（钱包） |
| 数据库 | PostgreSQL 16（每个模块一个 schema）、Redis 7（缓存 / 分布式锁 / nonce / 限流） |
| 对象存储 | S3 兼容自托管（pgsty/silo，MinIO fork；或外部 OSS/S3） |
| 链 | BSC 主网 56 / 测试网 97，USDT BEP-20（6 位精度） |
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
├── contracts/          # Foundry 合约工程（USDT 托管收款路由）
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
# 生产已有 PostgreSQL / Redis：填写 DB_HOST / REDIS_HOST（默认 host.docker.internal）
docker compose build
docker compose up -d
docker compose ps
```

compose 启动后端 API 与 MinIO（Nginx 使用已有独立服务）；数据库/缓存使用已有的 PostgreSQL / Redis（Linux 上不想改 PG/Redis 监听可用 `docker-compose.hostnet.yml` 走 host 网络）；`api-mobile` 先执行 Flyway，其它服务等它 healthy 后再启动（外部库未就绪时容器自动重启重试）。三个前端由 **Cloudflare Workers** 托管（各应用已有 `wrangler.toml`）；独立 Nginx 用 `infra/nginx/api.conf` 反代 `/api/*`（含 CORS），备份/回滚见 [运维手册](./docs/09-runbook.md)。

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

# 平台后台管理员钱包（多个用逗号分隔；启动时自动授予 PLATFORM_ADMIN）
# PLATFORM_ADMIN_WALLETS=0x439e2f2bdd81f65d564bcdbb574132d121052899

# 3) 前端
cd web && pnpm install && pnpm dev          # mobile:5173 / admin:5174 / merchant:5175
# 移动端 dev server 会把 /api 代理到 http://localhost:8081，先启动 mall-api-mobile
# 商户后台 dev server 会把 /api 代理到 http://localhost:8083，先启动 mall-api-merchant

# 4) 链上支付索引器（需要 BSC RPC；CHAIN_ENABLED=true 时启动轮询）
mvn -f platform/pom.xml -pl apps/mall-chain-indexer -am spring-boot:run
# 配置：CHAIN_ID / BSC_RPC_URL / USDT_ADDRESS / USDT_DECIMALS / PAYMENT_ROUTER_ADDRESS / CHAIN_CONFIRMATIONS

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
./scripts/e2e-anvil.sh                         # Anvil + MockUSDT + 真实 payOrder 全链路
./scripts/export-openapi.sh                    # 导出 openapi/*.json 并生成前端类型
k6 run scripts/load/k6-smoke.js                # 查询压测（BASE_URL 可覆盖）
```

## 使用 Agent（VS Code）

打开本仓库为工作区 → Copilot Chat → Agent 选择器：

| 场景 | Agent |
| --- | --- |
| 需求拆解、跨模块决策、排期 | `tech-lead` |
| 商品/商户/账号模块 | `backend-core` |
| 下单支付结算 | `order-payment` |
| 合约、链上监听、钱包签名 | `chain-engineer` |
| 迁移脚本与查询优化 | `data-engineer` |
| 移动端 DApp | `mobile-app` |
| 平台后台 | `console-admin` |
| 商户后台 | `console-merchant` |
| Docker / CI / 监控 | `devops` |
| 测试与验收 | `qa-engineer` |
| 安全评审（只读） | `security-auditor` |
| 文档 / OpenAPI / 运维手册 | `docs-writer` |

## 当前仓库状态

- ✅ 设计文档、Agent/Instruction/Prompt/Skill 全量可用
- ✅ 后端多模块骨架 + `identity` 模块可运行示例（钱包签名登录全链路）
- ✅ `merchant` / `catalog` / `inventory` 后端 M1 主链路：商户入驻审核、类目树、SPU/SKU 生命周期、公共搜索与详情、库存初始化/调整/预留
- ✅ `cart` / `pricing` / `order` 后端 M2 主链路：购物车、结算试算与抽佣快照、幂等下单、库存预留/释放、订单状态机、取消/查询、售后建单、worker 超时关单
- ✅ `payment` 后端 M3 主链路：支付意图、链上 `OrderPaid` 监听与确认数、重组回滚、支付超时、T+1 对账报告
- ✅ `fulfillment` / `settlement` 后端 M4 主链路：发货与物流单、确认收货/7 天自动完成、售后审批、链上退款事件、结算账本、提现批次与 `Withdrawn` 回填
- ✅ `marketing` 后端 M5 主链路：首页 Banner/楼层 CMS、秒杀场次与秒杀价、优惠券领取/校验/核销
- ✅ 移动端首页/搜索/详情/购物车/结算/订单/支付/订单详情（物流、确认收货、售后）已接入真实接口（`vite` dev 代理 `/api` → `localhost:8081`；分类入口已隐藏）
- ✅ 移动端首页聚合 Banner/楼层/秒杀、领券中心、结算优惠券；暖色渐变首屏、瀑布流卡片与渐变 TabBar；路由懒加载 + 图片懒加载 + PWA 离线壳
- ✅ 商户入驻：平台审核、商户后台状态门禁（移动端申请入口已移除，入驻由平台侧处理）
- ✅ 商户后台：钱包登录、订单发货、售后处理、结算账本与全额提现
- ✅ 平台后台：钱包登录、商户/类目/商品审核、属性模板、营销运营 CMS、订单仲裁与财务对账
- ✅ 账号密码注册/登录（v2.0）：`identity.credential` + BCrypt + 失败锁定；移动端「登录/注册」页、平台与商户后台双登录方式
- ✅ 邀请码与上下级（v2.0）：每个用户唯一邀请码，注册/首次钱包登录可绑定上级；「邀请好友」页展示邀请码、链接与好友列表
- ✅ 系统设置前端账号管理（v2.0）：分页查询移动端账号、冻结/启用、重置密码与强制改密
- ✅ 后台账号管理与强制改密（v2.0）：系统设置内新建/重置后台账号、强制下次登录改密，登录后拦截到改密页
- ✅ CSV 导出中文化（v2.0）：后台所有导出改为中文列名/中文文件名，UTF-8 BOM + CRLF 兼容 Excel
- ✅ 后台积分数据按团队查询与导出（v2.0）：兑换记录按上级钱包/账号筛选其多级团队，导出复用同一条件
- ✅ 积分产出（v2.0）：兑换后按本金每 10 天产出积分、最多 180 天，月化率后台可调、调整后下一期生效
- ✅ 商城商品积分兑换（v2.0）：后台配置 1 USDT=N 积分，全部商品只展示积分价并可兑换（仅记录，不走订单）
- ✅ 移动端精简（v2.0）：移除首页营销位/Logo/项目名/钱包连接入口，商品价格仅展示积分兑换数量
- ✅ 首页积分好物（v2.0）：首页直接展示积分商品并支持原地兑换（数量 + 支付密码）
- ✅ 用户端积分订单（v2.0）：个人中心「积分订单」页展示累计兑换与每笔兑换明细（商品/份数/积分/状态/时间）
- ✅ 用户端团队明细（v2.0）：积分页可查看全部层级下级的兑换记录与团队人数
- ✅ 后台兑换记录（v2.0）：展示兑换单号与钱包/账号，支持关键词/商品/状态/时间筛选与 CSV 导出
- ✅ 积分商品封面上传（v2.0）：复用 MinIO 对象存储（≤2MB，PNG/JPEG/WebP/GIF），商品保存返回 URL；历史 base64 封面兼容
- ✅ 积分商品编辑与逻辑删除（v2.0）：后台可编辑在售商品，删除只置 `deleted_at`，数据库不做物理删除
- ✅ 后台积分发放支持钱包地址或账号登录名（查询/发放同一入口）
- ✅ 积分多份兑换（v2.0）：一次可兑 1–99 份，按份扣积分/库存，每人限兑按累计份数校验
- ✅ 积分消费支付密码（v2.0）：6 位数字、BCrypt、连续 5 次失败锁定；个人中心「支付密码」设置/修改，兑换前强制校验
- ✅ `points` 积分域（v2.0）：后台发布积分商品 / 按钱包发放积分，移动端「积分」Tab 兑换与兑换记录（`docs/11-points.md`）
- ✅ 合约参考实现与 Foundry 测试（11 passed）；Anvil 本地真实支付闭环
- ✅ 质量门禁：Testcontainers 冒烟、Playwright 核心链路、OpenAPI 快照与类型生成
- 🚧 测试网真实支付/退款验收、预发 300 TPS 与灰度演练（需外部环境）
