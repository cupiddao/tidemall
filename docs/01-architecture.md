# 01 · 架构总览

## 1. 架构风格：模块化单体（Modular Monolith）

选择理由：

- **一致性优先**：订单、库存、支付、结算需要强一致事务；单体 + 单库可在本地事务内完成，避免 MVP 阶段的分布式事务。
- **边界可演进**：按领域切模块、每模块独立 schema、仅通过 `api` 包交互；将来 `payment` / `settlement` 可原样抽成独立服务。
- **部署成本低**：3 个 BFF 进程 + 2 个后台进程，一套 Postgres/Redis，`docker compose` 即可交付。

### 1.1 分层（每个模块内部）

```
com.tidemall.<module>
├── api/        # 对外契约：应用服务接口、DTO、查询模型（其它模块只可依赖这里）
├── app/        # 应用服务实现、事务边界、事件发布
├── domain/     # 实体、值对象、领域服务、仓储接口、状态机
└── infra/      # JPA 仓储实现、外部适配器（链、支付、对象存储）
```

依赖方向：`api ← app → domain ← infra`；`infra` 不反向依赖 `app`。禁止跨模块访问 `domain`/`infra`。

### 1.2 模块地图

| 模块 | 职责 | 对外提供 |
| --- | --- | --- |
| `identity` | 钱包签名登录、会话、用户资料、角色 | `AuthApi`、`UserApi` |
| `merchant` | 入驻审核、店铺、员工与权限、佣金配置 | `MerchantApi` |
| `catalog` | 类目/属性、SPU/SKU、媒体、上下架、搜索 | `CatalogApi` |
| `inventory` | 可售库存、预留、释放、扣减 | `InventoryApi` |
| `pricing` | 价格快照、活动价、优惠券试算 | `PricingApi` |
| `cart` | 购物车 | `CartApi` |
| `order` | 订单聚合、状态机、售后 | `OrderApi` |
| `payment` | 支付意图、链上事件、确认数、退款编排 | `PaymentApi` |
| `settlement` | 商户账本、佣金、打款批次 | `SettlementApi` |
| `fulfillment` | 发货、物流单 | `FulfillmentApi` |
| `review` | 评价与审核 | `ReviewApi` |
| `marketing` | Banner、秒杀、公告、首页楼层（CMS） | `MarketingApi` |
| `notification` | 站内信/推送/回调 | `NotificationApi` |
| `points` | 积分账户、后台发放、积分商品兑换 | `PointsApi` |
| `audit` | 操作审计、登录审计 | `AuditApi` |

### 1.3 依赖规则（ArchUnit 会强制）

```
apps/*        → 任意 modules/*/api, libs/*
modules/A     → modules/B/api (允许), modules/B/domain (禁止)
modules/A     → modules/A/* (允许)
任何模块       → libs/* (允许)
```

跨模块**写操作**只允许两种方式：调用对方 `api` 的应用服务，或发布领域事件（Outbox）。
不允许直接 `UPDATE` 其它模块的表；报表类只读可使用只读视图。

## 2. 运行时拓扑

```mermaid
flowchart LR
  subgraph Clients
    M[Mobile DApp / PWA<br/>React 19 + wagmi]
    A[Platform Admin<br/>React + AntD]
    S[Merchant Console<br/>React + AntD]
  end

  NG[Nginx / TLS / 静态资源]

  subgraph Backend[Java 25 · Spring Boot]
    AM[mall-api-mobile :8081]
    AA[mall-api-admin :8082]
    AS[mall-api-merchant :8083]
    WK[mall-worker :8084]
    CI[mall-chain-indexer]
  end

  PG[(PostgreSQL 16<br/>schema per module)]
  RD[(Redis 7<br/>cache · lock · nonce)]
  OS[(MinIO / S3)]
  BSC[BSC RPC<br/>USDT + MallPaymentRouter]

  M --> NG --> AM
  A --> NG --> AA
  S --> NG --> AS
  AM & AA & AS & WK & CI --> PG
  AM & AA & AS & CI --> RD
  AM & AA & AS --> OS
  CI -->|eth_getLogs / confirmations| BSC
  M -->|personal_sign / sendTransaction| BSC
  CI -->|OrderPaid / Refunded| PG
  WK -->|关闭超时单 / 结算批次 / 通知| PG
```

- **BFF 只做编排**：鉴权、参数校验、聚合、限流；不含业务规则。
- **worker**：超时关单、库存释放补偿、结算批次、通知重试、对账任务（`@Scheduled` + ShedLock）。
- **chain-indexer**：唯一与链交互的后端进程；不暴露公网端口，仅 actuator 内网端口。

## 3. 关键流程

### 3.1 钱包登录

```mermaid
sequenceDiagram
  participant U as 钱包
  participant W as Mobile
  participant API as api-mobile
  participant R as Redis
  participant DB as Postgres
  W->>API: POST /auth/nonce {address, chainId}
  API->>R: SET auth:nonce:{addr} (TTL 300s)
  API-->>W: {nonce, message, expiresAt}
  W->>U: personal_sign(message)
  U-->>W: signature
  W->>API: POST /auth/verify {address, signature, nonce}
  API->>R: GETDEL nonce（一次性）
  API->>API: ecrecover / EIP-1271 校验 + 域校验
  API->>DB: upsert app_user / wallet_address / refresh_token
  API-->>W: {accessToken(15m), refreshToken(30d)}
```

### 3.2 下单支付（托管模式）

```mermaid
sequenceDiagram
  participant W as Mobile
  participant API as api-mobile
  participant O as order
  participant I as inventory
  participant P as payment
  participant C as chain-indexer
  participant SC as MallPaymentRouter
  W->>API: POST /orders（选 cart items）
  API->>I: reserve(items)
  API->>O: createOrder(快照价格/地址)
  API-->>W: orderNo + paymentIntent(orderKey, amount, fee, deadline)
  W->>SC: payOrder(orderKey, merchant, amount, deadline)（USDT approve + 调用）
  SC-->>C: OrderPaid 事件
  C->>P: 确认数 ≥ 3 → CONFIRMED（幂等）
  P->>O: markPaid(orderId)
  O->>I: commit(items)
  P->>P: 写 settlement 待结算账本
```

### 3.3 退款 / 仲裁

`AFTER_SALE` 发起 → 商户/平台审批 → `payment.refund()` → 合约 `refund(orderKey)`（释放前原路退回；释放后走平台资金池）→ `Refunded` 事件 → 订单 `REFUNDED` + 反向账本。

## 4. 一致性与幂等

| 场景 | 方案 |
| --- | --- |
| 跨模块事件 | **Outbox 表 + 定时投递**（先本地事务写 outbox，再异步派发；消费端幂等表） |
| 链上事件 | 唯一键 `(tx_hash, log_index)`；重组织处理：`block_hash` 变化则回滚到 `SAFE_BLOCK` 重放 |
| 支付回调 | `payment_intent.status` 状态机 CAS + `orderKey` 唯一约束 |
| 下单 | 客户端 `Idempotency-Key` + `(buyer_id, idempotency_key)` 唯一索引 |
| 库存 | `UPDATE stock SET available = available - ? WHERE sku_id = ? AND available >= ?` 乐观扣减 |

## 5. 缓存与锁

| 用途 | Key | TTL |
| --- | --- | --- |
| 登录 nonce | `auth:nonce:{chainId}:{address}` | 300s（一次性） |
| 商品详情 | `catalog:spu:{id}` | 60s（写后失效） |
| 首页楼层 | `marketing:home:{locale}` | 30s |
| 限流 | `rl:{route}:{subject}` | 1s/60s 滑窗 |
| 分布式锁 | `lock:order:{orderNo}` / `lock:settle:{period}` | 30s，ShedLock 用于定时任务 |

## 6. 可观测性

- **日志**：JSON 结构化，字段 `traceId / userId / orderNo / txHash`，禁止打印签名、私钥、完整收货信息。
- **指标**：Micrometer → Prometheus；核心 SLI：支付确认耗时、链上事件积压、outbox 积压、P99 接口延迟。
- **追踪**：OpenTelemetry（trace 贯穿 HTTP → DB → outbox → indexer）。
- **告警**：`chain_event` 落后链头 > 30 区块、支付确认失败率 > 2%、对账差异 > 0。

## 7. 架构决策记录（ADR）

| # | 决策 | 备选 | 结论 |
| --- | --- | --- | --- |
| ADR-001 | 模块化单体 | 微服务 | 采用单体；支付/结算预留拆分 |
| ADR-002 | schema-per-module | 单 schema | 采用独立 schema，便于权限收敛与拆分 |
| ADR-003 | 链上托管分账 | 平台归集钱包 | 默认托管；归集模式作为可选配置 |
| ADR-004 | 钱包签名登录（无密码） | 手机号+验证码 | 采用钱包登录；手机号仅作可选绑定 |
| ADR-005 | Outbox 而非 MQ | Kafka/RabbitMQ | MVP 用 Outbox；峰值期再接 Kafka |
| ADR-006 | 金额 BIGINT minor units | BigDecimal | 采用 BIGINT，杜绝精度问题 |
| ADR-007 | H5 PWA + Capacitor | React Native | 保持 React 技术栈一致，先 PWA 后套壳上架 |
