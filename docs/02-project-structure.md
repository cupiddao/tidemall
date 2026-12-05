# 02 · 项目结构与目录职责

## 1. 顶层

```
open-mall/
├── .github/                     # VS Code 定制化（Agent / 指令 / Prompt / Skill）与 CI
├── .vscode/                     # 推荐扩展与工作区设置（Java / Solidity / Tailwind / Docker）
├── docs/                        # 设计文档（本目录）
├── platform/                    # 后端：Maven 多模块（libs + modules + apps）
├── web/                         # 前端：pnpm workspace（3 个 app + 2 个 package）
├── contracts/                   # Foundry 合约工程
├── infra/                       # Docker Compose、Nginx、监控
└── scripts/                     # 本地脚本（起停、重置库、生成 API 客户端）
```

## 2. 后端 `platform/`

```
platform/
├── pom.xml                              # 父 POM：Spring Boot 3.5 / Java 25 / 依赖与插件版本
├── libs/                                # 与业务无关的技术能力
│   ├── mall-common-core/                # Money、ErrorCode、BizException、PageResult、雪花/UUID
│   ├── mall-common-web/                 # 统一响应、全局异常、TraceId、请求日志、限流切面
│   ├── mall-common-persistence/         # BaseEntity、审计列、JSONB TypeHandler、JPA 配置
│   ├── mall-common-security/            # JWT、钱包签名校验（EIP-191/1271）、@RequireRole
│   └── mall-common-events/              # Outbox 实体/仓储、事件信封、投递器 SPI
├── modules/                             # 领域模块（每个模块 = 独立 schema + 独立 api 包）
│   ├── mall-identity/                   # ★ 已提供完整示例：nonce → 签名校验 → JWT
│   ├── mall-merchant/                   # 入驻、店铺、员工、佣金
│   ├── mall-catalog/                    # 类目、SPU/SKU、媒体、搜索
│   ├── mall-inventory/                  # 库存预留/释放/扣减
│   ├── mall-pricing/                    # 价格快照、活动价、优惠券试算
│   ├── mall-cart/                       # 购物车
│   ├── mall-order/                      # 订单聚合、状态机、售后
│   ├── mall-payment/                    # 支付意图、链事件、确认、退款
│   ├── mall-settlement/                 # 商户账本、佣金、打款
│   ├── mall-fulfillment/                # 发货与物流
│   ├── mall-review/                     # 评价
│   ├── mall-marketing/                  # Banner/秒杀/公告/首页楼层
│   ├── mall-points/                     # 积分账户/发放/积分商品兑换
│   ├── mall-notification/               # 站内信/推送
│   └── mall-audit/                      # 审计日志
└── apps/                                # 可独立部署的 Spring Boot 进程
    ├── mall-api-mobile/                 # :8081  /api/app/**      面向 DApp
    ├── mall-api-admin/                  # :8082  /api/admin/**    面向平台后台
    ├── mall-api-merchant/               # :8083  /api/merchant/** 面向商户后台
    ├── mall-worker/                     # :8084  定时任务（关单/结算/对账/通知重试）
    └── mall-chain-indexer/              # :8085  链上监听（不对外暴露）
```

### 2.1 单个模块内部

```
mall-order/
├── pom.xml
└── src/
    ├── main/java/com/tidemall/order/
    │   ├── api/            # OrderApi、OrderView、CreateOrderCommand（跨模块唯一入口）
    │   ├── app/            # OrderApplicationService（@Transactional 边界在这里）
    │   ├── domain/         # Order、OrderItem、OrderStatus、状态机、OrderRepository
    │   ├── infra/          # JpaOrderRepository、OrderPaidListener、外部适配器
    │   └── package-info.java   # @ApplicationModule(displayName = "Order")
    ├── main/resources/db/migration/order/   # 本模块 Flyway 脚本（V1__init.sql ...）
    └── test/java/...       # 单元 + @ApplicationModuleTest
```

### 2.2 模块间通信

| 方式 | 用法 | 示例 |
| --- | --- | --- |
| 同步调用 | 需要立即结果 | `order` → `InventoryApi.reserve()` |
| 领域事件 | 解耦、可重试 | `PaymentConfirmed` → `order.markPaid()` / `settlement.record()` |
| 只读查询 | 报表/跨模块列表 | `catalog` 提供 `SpuQueryApi`，禁止直接 join 表 |

## 3. 前端 `web/`

```
web/
├── package.json                 # pnpm workspace 根：dev/build/lint/test 聚合
├── pnpm-workspace.yaml
├── turbo.json                   # 构建缓存与任务编排
├── tsconfig.base.json
├── packages/
│   ├── shared/                  # 生成的 OpenAPI 客户端、类型、金额格式化、钱包常量
│   └── ui/                      # 设计令牌（tokens.css）与通用组件
└── apps/
    ├── mobile/                  # :5173  React 19 + Vite + Tailwind + wagmi  （PWA/Capacitor 壳）
    │   ├── public/manifest.webmanifest
    │   └── src/
    │       ├── main.tsx / App.tsx（路由 + 底部 Tab）
    │       ├── lib/{api.ts,wagmi.ts}
    │       ├── components/{TabBar,ProductCard,WalletButton}.tsx
    │       └── pages/{Home,Category,Cart,Profile,Product,Checkout,Orders}.tsx
    ├── admin/                   # :5174  React + AntD 5（平台后台）
    └── merchant/                # :5175  React + AntD 5（商户后台）
```

**约定**
- 请求一律走 `packages/shared/src/api.ts`（由 OpenAPI 生成，禁止手写 fetch）。
- 金额展示统一 `formatUsdt(minor)`；链上交互统一走 `packages/shared/src/chain.ts`。
- 移动端页面按 `docs/05-ui-spec.md` 的 375px 设计稿实现；PC 端以 AntD 主题令牌为准。

## 4. 合约 `contracts/`

```
contracts/
├── foundry.toml
├── remappings.txt
├── src/
│   ├── MallPaymentRouter.sol    # 收款、分账、托管、退款、提现
│   └── mock/MockUSDT.sol        # 测试网/本地 USDT（6 位精度）
├── test/MallPaymentRouter.t.sol # 支付/分账/托管释放/退款/重放
└── script/Deploy.s.sol          # BSC 56 / 97 部署脚本
```

## 5. 基础设施 `infra/`

```
infra/
├── docker-compose.yml           # 5 个后端 / worker / minio（Nginx 与前端为独立服务）
├── docker-compose.hostnet.yml   # Linux 覆盖：后端使用 host 网络直连本机 PG/Redis
├── .env.example                 # 端口、数据库、RPC、合约地址、JWT 密钥
├── docker/{api.Dockerfile,chain-indexer.Dockerfile}
├── nginx/api.conf               # 供独立 Nginx 使用：/api/* 反代 + CORS
├── nginx/minio.conf             # 供独立 Nginx 使用：对象存储公网读取（s3.csbot.win）
└── observability/prometheus.yml
```

## 6. 分支与提交

- 分支：`main`（可发布）、`feat/<module>-<topic>`、`fix/<topic>`；禁止直接推 `main`。
- 提交：Conventional Commits（`feat(order): ...`、`fix(payment): ...`），一个提交只做一件事。
- 每个模块的 Flyway 脚本只允许 **新增**，已合入的脚本禁止修改（checksum 校验会失败）。

## 7. 端口与域名（本地）

| 服务 | 端口 | 路径 / 部署 |
| --- | --- | --- |
| 独立 Nginx | 443 | `/api/app/`、`/api/admin/`、`/api/merchant/`（配置文件 infra/nginx/api.conf） |
| api-mobile | 8081 | 127.0.0.1（供 Nginx 反代） |
| api-admin | 8082 | 127.0.0.1（供 Nginx 反代） |
| api-merchant | 8083 | 127.0.0.1（供 Nginx 反代） |
| mobile（开发） | 5173 | 生产：Cloudflare Workers |
| admin（开发） | 5174 | 生产：Cloudflare Workers |
| merchant（开发） | 5175 | 生产：Cloudflare Workers |
| Postgres / Redis / 对象存储 | 5432 / 6379 / 9000(9001) | PG/Redis 为已有实例；对象存储为 pgsty/silo（MinIO fork） |
