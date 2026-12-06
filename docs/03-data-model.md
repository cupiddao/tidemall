# 03 · 数据模型与状态机

## 1. 约定

- 每个模块独立 schema：`identity`、`merchant`、`catalog`、`inventory`、`pricing`、`cart`、`orders`、`payment`、`settlement`、`fulfillment`、`review`、`marketing`、`points`、`notification`、`audit`。
- 主键：`UUID`（应用侧生成，避免分布式迁移时的序列冲突）；业务单号另设 `*_no` 唯一列。
- 金额：`BIGINT` 最小单位（USDT 6 位小数），列名 `*_minor`；`currency CHAR(8)` 固定 `USDT`。
- 审计列：`created_at / updated_at / created_by / updated_by`（`mall-common-persistence` 自动填充）。
- 软删：`deleted_at TIMESTAMPTZ`；账本类表只追加，禁止 UPDATE 金额。
- 扩展字段：`attrs JSONB`，需建 GIN 索引的才建。
- Flyway 版本号在单体中**全局递增**，目录按模块分：`identity` V1、`merchant` V2、`catalog` V3、`inventory` V4、`cart` V5、`orders` V6、`payment` V7/V10、`fulfillment` V8、`settlement` V9、`orders` V11、`marketing` V12/V13、`catalog` V14、`merchant` V15、`points` V16/V20、`identity` V17/V18/V19/V22；新增模块继续取当前最大版本 +1，不改历史脚本。所有进程通过 `mall-migrations` 聚合依赖获得同一份迁移历史。

## 2. 核心 ER（简化）

```mermaid
erDiagram
  APP_USER ||--o{ WALLET_ADDRESS : owns
  APP_USER ||--o{ USER_ROLE : has
  APP_USER ||--o{ MERCHANT : "applies/owns"
  MERCHANT ||--o{ MERCHANT_STAFF : employs
  MERCHANT ||--o{ SPU : sells
  SPU ||--o{ SKU : contains
  SKU ||--|| STOCK : "stocked by"
  APP_USER ||--o| CART : has
  CART ||--o{ CART_ITEM : contains
  APP_USER ||--o{ ORDERS : places
  MERCHANT ||--o{ ORDERS : fulfills
  ORDERS ||--|{ ORDER_ITEM : contains
  ORDERS ||--o{ PAYMENT_INTENT : "paid by"
  PAYMENT_INTENT ||--o{ REFUND : "refunded by"
  ORDERS ||--o| SHIPMENT : ships
  ORDERS ||--o{ SETTLEMENT_LEDGER : "settles"
  ORDER_ITEM ||--o| REVIEW : "reviewed by"
```

## 3. 关键表 DDL（节选，最终以 Flyway 脚本为准）

### 3.1 identity

```sql
CREATE SCHEMA IF NOT EXISTS identity;

CREATE TABLE identity.app_user (
  id             UUID PRIMARY KEY,
  primary_wallet TEXT NOT NULL UNIQUE,             -- 应用层统一转小写后写入
  nickname       TEXT,
  avatar_url     TEXT,
  email          CITEXT,
  status         TEXT NOT NULL DEFAULT 'ACTIVE',   -- ACTIVE | FROZEN | CLOSED
  created_at     TIMESTAMPTZ NOT NULL DEFAULT now(),
  updated_at     TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE TABLE identity.wallet_address (
  id         UUID PRIMARY KEY,
  user_id    UUID NOT NULL REFERENCES identity.app_user(id),
  chain_id   BIGINT NOT NULL,
  address    TEXT NOT NULL,
  is_primary BOOLEAN NOT NULL DEFAULT FALSE,
  created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
  UNIQUE (chain_id, address)
);

CREATE TABLE identity.refresh_token (
  id         UUID PRIMARY KEY,
  user_id    UUID NOT NULL REFERENCES identity.app_user(id),
  token_hash BYTEA NOT NULL UNIQUE,                -- SHA-256(token)
  device_id  TEXT,
  user_agent TEXT,
  expires_at TIMESTAMPTZ NOT NULL,
  revoked_at TIMESTAMPTZ,
  created_at TIMESTAMPTZ NOT NULL DEFAULT now()
);
CREATE INDEX idx_refresh_user ON identity.refresh_token(user_id) WHERE revoked_at IS NULL;

CREATE TABLE identity.login_audit (
  id         BIGSERIAL PRIMARY KEY,
  user_id    UUID,
  address    TEXT NOT NULL,
  chain_id   BIGINT NOT NULL,
  result     TEXT NOT NULL,                        -- OK | BAD_SIGNATURE | NONCE_EXPIRED | ...
  ip         INET,
  created_at TIMESTAMPTZ NOT NULL DEFAULT now()
);
```

### 3.2 merchant

```sql
CREATE TABLE merchant.merchant (
  id             UUID PRIMARY KEY,
  owner_user_id  UUID NOT NULL,
  name           TEXT NOT NULL,
  slug           CITEXT NOT NULL UNIQUE,
  type           TEXT NOT NULL,                    -- INDIVIDUAL | COMPANY
  status         TEXT NOT NULL,                    -- PENDING | ACTIVE | SUSPENDED | REJECTED
  commission_bps INT NOT NULL DEFAULT 500,         -- 5%
  payout_address TEXT NOT NULL,                    -- 收款/结算钱包（小写）
  kyc            JSONB NOT NULL DEFAULT '{}',
  created_at     TIMESTAMPTZ NOT NULL DEFAULT now(),
  updated_at     TIMESTAMPTZ NOT NULL DEFAULT now()
);
CREATE UNIQUE INDEX uq_merchant_payout ON merchant.merchant(payout_address);

CREATE TABLE merchant.payout_address_change (       -- 收款地址轮换审计（只追加）
  id          UUID PRIMARY KEY,
  merchant_id UUID NOT NULL REFERENCES merchant.merchant (id) ON DELETE CASCADE,
  old_address TEXT NOT NULL,
  new_address TEXT NOT NULL,
  changed_by  UUID NOT NULL,                        -- identity.app_user，跨模块不建外键
  created_at  TIMESTAMPTZ NOT NULL DEFAULT now(),
  CONSTRAINT ck_payout_change_lower CHECK (old_address = lower(old_address)
      AND new_address = lower(new_address)),
  CONSTRAINT ck_payout_change_diff CHECK (old_address <> new_address)
);
CREATE INDEX idx_payout_change_merchant_created
  ON merchant.payout_address_change (merchant_id, created_at DESC);
```

### 3.3 catalog / inventory

```sql
CREATE TABLE catalog.category (
  id UUID PRIMARY KEY, parent_id UUID REFERENCES catalog.category(id),
  name TEXT NOT NULL, icon_url TEXT, sort INT NOT NULL DEFAULT 0,
  level SMALLINT NOT NULL, path TEXT NOT NULL,      -- '1/12/103' 便于子树查询
  status TEXT NOT NULL DEFAULT 'ACTIVE'
);

CREATE TABLE catalog.spu (
  id UUID PRIMARY KEY, merchant_id UUID NOT NULL, category_id UUID NOT NULL,
  title TEXT NOT NULL, subtitle TEXT, description TEXT,
  cover_url TEXT, status TEXT NOT NULL DEFAULT 'DRAFT', -- DRAFT|PENDING|ON_SALE|OFF_SALE|REJECTED
  attrs JSONB NOT NULL DEFAULT '{}', search_tsv TSVECTOR,
  created_at TIMESTAMPTZ NOT NULL DEFAULT now(), updated_at TIMESTAMPTZ NOT NULL DEFAULT now()
);
CREATE INDEX idx_spu_search ON catalog.spu USING GIN (search_tsv);
CREATE INDEX idx_spu_list ON catalog.spu (status, category_id, created_at DESC);

CREATE TABLE catalog.sku (
  id UUID PRIMARY KEY, spu_id UUID NOT NULL REFERENCES catalog.spu(id),
  sku_code TEXT NOT NULL, title TEXT NOT NULL, attrs JSONB NOT NULL DEFAULT '{}',
  image_url TEXT, price_minor BIGINT NOT NULL, original_price_minor BIGINT,
  status TEXT NOT NULL DEFAULT 'ACTIVE',
  UNIQUE (spu_id, sku_code)
);

CREATE TABLE inventory.stock (
  sku_id UUID PRIMARY KEY, available INT NOT NULL DEFAULT 0,
  reserved INT NOT NULL DEFAULT 0, version BIGINT NOT NULL DEFAULT 0,
  updated_at TIMESTAMPTZ NOT NULL DEFAULT now(),
  CHECK (available >= 0), CHECK (reserved >= 0)
);
```

### 3.3.1 cart

```sql
CREATE TABLE cart.cart_item (
  id UUID PRIMARY KEY, buyer_id UUID NOT NULL, sku_id UUID NOT NULL,
  qty INT NOT NULL CHECK (qty BETWEEN 1 AND 99),
  selected BOOLEAN NOT NULL DEFAULT TRUE,
  created_at TIMESTAMPTZ NOT NULL DEFAULT now(), updated_at TIMESTAMPTZ NOT NULL DEFAULT now(),
  UNIQUE (buyer_id, sku_id)
);
```

购物车只存 `sku_id + qty + selected`，标题/价格/可售状态在读取时实时取 `catalog`，避免价格快照过期。

### 3.4 orders / payment / settlement

```sql
CREATE TABLE orders.orders (
  id UUID PRIMARY KEY, order_no TEXT NOT NULL UNIQUE, idempotency_key TEXT,
  buyer_id UUID NOT NULL, merchant_id UUID NOT NULL,
  status TEXT NOT NULL,                              -- 见 §4
  currency CHAR(8) NOT NULL DEFAULT 'USDT',
  subtotal_minor BIGINT NOT NULL, shipping_minor BIGINT NOT NULL DEFAULT 0,
  discount_minor BIGINT NOT NULL DEFAULT 0, total_minor BIGINT NOT NULL,
  address_snapshot JSONB NOT NULL, buyer_note TEXT,
  payment_deadline TIMESTAMPTZ NOT NULL,
  paid_at TIMESTAMPTZ, completed_at TIMESTAMPTZ,
  created_at TIMESTAMPTZ NOT NULL DEFAULT now(), updated_at TIMESTAMPTZ NOT NULL DEFAULT now(),
  UNIQUE (buyer_id, idempotency_key)
);
CREATE INDEX idx_orders_buyer ON orders.orders (buyer_id, created_at DESC);
CREATE INDEX idx_orders_merchant ON orders.orders (merchant_id, status, created_at DESC);
CREATE INDEX idx_orders_deadline ON orders.orders (payment_deadline) WHERE status = 'AWAITING_PAYMENT';

CREATE TABLE orders.order_item (
  id UUID PRIMARY KEY, order_id UUID NOT NULL REFERENCES orders.orders(id),
  spu_id UUID NOT NULL, sku_id UUID NOT NULL,
  spu_title TEXT NOT NULL, sku_attrs JSONB NOT NULL, image_url TEXT,
  unit_price_minor BIGINT NOT NULL, qty INT NOT NULL,
  amount_minor BIGINT NOT NULL, commission_bps INT NOT NULL,
  UNIQUE (order_id, sku_id)
);

CREATE TABLE payment.payment_intent (
  id UUID PRIMARY KEY,
  order_id UUID NOT NULL, order_key BYTEA NOT NULL UNIQUE,   -- bytes32
  chain_id BIGINT NOT NULL, token_address CITEXT NOT NULL,
  amount_minor BIGINT NOT NULL, fee_bps INT NOT NULL,
  merchant_address TEXT NOT NULL, payer_address TEXT,
  status TEXT NOT NULL,                                       -- 见 §5
  tx_hash TEXT, block_number BIGINT, log_index INT, confirmations INT NOT NULL DEFAULT 0,
  expires_at TIMESTAMPTZ NOT NULL, confirmed_at TIMESTAMPTZ,
  created_at TIMESTAMPTZ NOT NULL DEFAULT now(), updated_at TIMESTAMPTZ NOT NULL DEFAULT now()
);
CREATE INDEX idx_pi_order ON payment.payment_intent(order_id);
CREATE INDEX idx_pi_status ON payment.payment_intent(status, expires_at);

CREATE TABLE payment.chain_event (
  id BIGSERIAL PRIMARY KEY,
  chain_id BIGINT NOT NULL, block_number BIGINT NOT NULL, block_hash TEXT NOT NULL,
  tx_hash TEXT NOT NULL, log_index INT NOT NULL,
  contract_address TEXT NOT NULL, event_type TEXT NOT NULL,
  order_key BYTEA, payload JSONB NOT NULL, confirmations INT NOT NULL DEFAULT 0,
  processed_at TIMESTAMPTZ, created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
  UNIQUE (chain_id, tx_hash, log_index)
);

CREATE TABLE settlement.ledger_entry (
  id UUID PRIMARY KEY, merchant_id UUID NOT NULL, order_id UUID,
  entry_type TEXT NOT NULL,             -- SALE | COMMISSION | REFUND | ADJUSTMENT | PAYOUT
  amount_minor BIGINT NOT NULL,         -- 有符号：收入为正，支出为负
  status TEXT NOT NULL,                 -- PENDING | AVAILABLE | PAID | REVERSED
  available_at TIMESTAMPTZ,
  created_at TIMESTAMPTZ NOT NULL DEFAULT now()
);
CREATE UNIQUE INDEX uq_ledger_order_entry ON settlement.ledger_entry (order_id, entry_type)
  WHERE order_id IS NOT NULL;
CREATE INDEX idx_ledger_merchant ON settlement.ledger_entry (merchant_id, status, created_at DESC);

CREATE TABLE settlement.payout (
  id UUID PRIMARY KEY, payout_no TEXT NOT NULL, merchant_id UUID NOT NULL,
  payout_address TEXT NOT NULL, amount_minor BIGINT NOT NULL,
  status TEXT NOT NULL,                 -- REQUESTED | SUBMITTED | CONFIRMED | CANCELLED
  chain_id BIGINT, tx_hash TEXT, submitted_at TIMESTAMPTZ, confirmed_at TIMESTAMPTZ
);

CREATE TABLE fulfillment.shipment (
  id UUID PRIMARY KEY, shipment_no TEXT NOT NULL, order_id UUID NOT NULL,
  merchant_id UUID NOT NULL, carrier TEXT NOT NULL, tracking_no TEXT NOT NULL,
  status TEXT NOT NULL,                 -- SHIPPED | DELIVERED
  shipped_at TIMESTAMPTZ NOT NULL, delivered_at TIMESTAMPTZ,
  UNIQUE (order_id)
);
```

CREATE TABLE marketing.banner (
  id UUID PRIMARY KEY, title TEXT NOT NULL, image_url TEXT NOT NULL,
  link_type TEXT NOT NULL, link_value TEXT, sort INT NOT NULL, status TEXT NOT NULL,
  starts_at TIMESTAMPTZ, ends_at TIMESTAMPTZ
);
CREATE TABLE marketing.home_floor (
  id UUID PRIMARY KEY, code TEXT NOT NULL UNIQUE, title TEXT NOT NULL, subtitle TEXT,
  floor_type TEXT NOT NULL, config JSONB NOT NULL DEFAULT '{}'::jsonb,
  sort INT NOT NULL, status TEXT NOT NULL
);
CREATE TABLE marketing.flash_sale (
  id UUID PRIMARY KEY, title TEXT NOT NULL, starts_at TIMESTAMPTZ NOT NULL,
  ends_at TIMESTAMPTZ NOT NULL, status TEXT NOT NULL
);
CREATE TABLE marketing.flash_sale_item (
  id UUID PRIMARY KEY, sale_id UUID NOT NULL, spu_id UUID NOT NULL, sku_id UUID NOT NULL,
  sale_price_minor BIGINT NOT NULL, original_price_minor BIGINT,
  stock INT NOT NULL, sold INT NOT NULL, sort INT NOT NULL, UNIQUE (sale_id, sku_id)
);
CREATE TABLE marketing.coupon (
  id UUID PRIMARY KEY, code TEXT NOT NULL UNIQUE, name TEXT NOT NULL,
  type TEXT NOT NULL, value BIGINT NOT NULL, min_spend_minor BIGINT NOT NULL,
  max_discount_minor BIGINT, total INT NOT NULL, claimed INT NOT NULL,
  per_user_limit INT NOT NULL, starts_at TIMESTAMPTZ NOT NULL, ends_at TIMESTAMPTZ NOT NULL,
  status TEXT NOT NULL
);
CREATE TABLE marketing.coupon_claim (
  id UUID PRIMARY KEY, coupon_id UUID NOT NULL, user_id UUID NOT NULL,
  status TEXT NOT NULL, order_id UUID, used_at TIMESTAMPTZ,
  UNIQUE (coupon_id, user_id)
);
```

> 实际 Flyway：V6 订单主表与佣金快照；V8 `fulfillment.shipment`；V9 `settlement.ledger_entry` / `payout`；
> V10 支付退款字段与状态；V11 售后审批字段；V12 营销（banner / home_floor / flash_sale / coupon / coupon_claim）；V13 优惠券每人限领索引调整；V14 属性模板；V15 收款地址变更审计；V16 积分域（account / ledger / product / redemption）；V17 账号密码凭证（`identity.credential`，`app_user.primary_wallet` 改为可空）；V18 支付密码（`identity.payment_password`）；V19 邀请码与上下级（`app_user.invite_code / referrer_id / invited_at`）；V20 积分商品逻辑删除（`points.product.deleted_at`）；V23 积分产出（`points.setting`、`points.yield_position`、ledger 增加 `YIELD`）；V22 强制改密标记（`identity.credential.must_change_password`）。
> 以上节选仅保留核心字段，最终以迁移脚本为准。

## 4. 订单状态机

```mermaid
stateDiagram-v2
  [*] --> AWAITING_PAYMENT: 下单（锁库存）
  AWAITING_PAYMENT --> PAID: 支付确认
  AWAITING_PAYMENT --> CLOSED: 15min 超时 / 用户取消
  PAID --> FULFILLING: 商户接单
  PAID --> REFUNDING: 未接单退款
  FULFILLING --> SHIPPED: 发货
  SHIPPED --> COMPLETED: 确认收货 / 7 天自动
  COMPLETED --> AFTER_SALE: 售后期内申请
  AFTER_SALE --> REFUNDING: 同意退款
  AFTER_SALE --> COMPLETED: 拒绝/关闭
  REFUNDING --> REFUNDED: 链上退款成功
  REFUNDED --> [*]
  COMPLETED --> [*]
  CLOSED --> [*]
```

| 状态 | 可执行动作 | 触发方 |
| --- | --- | --- |
| `AWAITING_PAYMENT` | 支付、取消、超时关闭 | 买家 / worker |
| `PAID` | 接单、发起退款 | 商户 / 平台 |
| `FULFILLING` | 发货 | 商户 |
| `SHIPPED` | 确认收货、自动完成 | 买家 / worker |
| `COMPLETED` | 申请售后、结算释放 | 买家 / 定时任务 |
| `AFTER_SALE` | 同意/拒绝 | 商户 / 平台仲裁 |
| `REFUNDING` | 等待链上回执 | payment 模块 |

**规则**
- 状态变更只能通过 `Order.transition(target, actor)`，非法流转抛 `IllegalStateTransition`。
- 每次变更写 `order_status_history`（from, to, actor, reason, at）。
- `PAID` 之前不得发货；`REFUNDING` 期间冻结结算。

## 5. 支付状态机

```mermaid
stateDiagram-v2
  [*] --> INITIATED: 创建 PaymentIntent
  INITIATED --> EXPIRED: 超过 expires_at 未上链
  INITIATED --> TX_SEEN: 监听到 OrderPaid（0 确认）
  TX_SEEN --> CONFIRMING: 1..2 确认
  CONFIRMING --> CONFIRMED: ≥ 3 确认
  TX_SEEN --> REORGED: 区块哈希变化
  CONFIRMING --> REORGED: 区块哈希变化
  REORGED --> INITIATED: 清理后重放
  CONFIRMED --> REFUND_PENDING: 发起退款
  REFUND_PENDING --> REFUNDED: Refunded 事件确认
  INITIATED --> UNDERPAID: 金额不足（人工处理）
  TX_SEEN --> LATE_PAYMENT: 订单已关闭/超时后确认
  CONFIRMING --> LATE_PAYMENT: 订单已关闭/超时后确认
  CONFIRMED --> REFUND_PENDING: 售后同意，生成退款指令
  REFUND_PENDING --> REFUNDED: OrderRefunded 事件确认
```

- 支付相关表：`payment.payment_intent`、`payment.chain_event`（`(chain_id, tx_hash, log_index)` 唯一）、`payment.recon_report`、`payment.indexer_cursor`。
- 链上事件是唯一事实源：`OrderPaid` 达到确认数后由 payment 调用 `OrderApi.markPaid` 推进订单；回滚只把 intent 标记 `REORGED`，订单需通过对账人工冲正。

- 唯一可信来源是**链上事件**，前端回传的 `txHash` 仅作为「加速提示」，必须等 indexer 判定。
- 确认数 `confirmations` 由 indexer 每轮刷新；`CONFIRMED` 之后不再改变（除人工冲正）。

## 6. 金额与抽佣计算

```
fee        = amount * commissionBps / 10_000          // 向下取整（合约同算法）
merchantAmt= amount - fee
```
- 链下 `commission_bps` 来源优先级：`sku/类目活动覆盖` > `merchant.commission_bps` > 平台默认。
- 平台后台修改 `merchant.commission_bps` 时，会先通过费率管理员账户把同一 bps 写入
  `MallPaymentRouter.setMerchantFeeBps`；存在待付款订单或未终态支付意图时禁止改费率，避免链上费率与意图快照不一致。
- 下单时把 `commission_bps` **快照**到 `order_item`，之后改费率不影响存量订单。
- 所有取整规则与合约保持完全一致，`payment` 模块有对账测试覆盖（金额尾差 ≤ 1 minor）。
