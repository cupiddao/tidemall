CREATE SCHEMA IF NOT EXISTS orders;

CREATE TABLE orders.orders (
    id                UUID PRIMARY KEY,
    order_no          TEXT        NOT NULL,
    idempotency_key   TEXT        NOT NULL,
    buyer_id          UUID        NOT NULL,
    merchant_id       UUID        NOT NULL,
    status            TEXT        NOT NULL,
    currency          VARCHAR(8)  NOT NULL DEFAULT 'USDT',
    subtotal_minor    BIGINT      NOT NULL,
    shipping_minor    BIGINT      NOT NULL DEFAULT 0,
    discount_minor    BIGINT      NOT NULL DEFAULT 0,
    total_minor       BIGINT      NOT NULL,
    commission_minor  BIGINT      NOT NULL DEFAULT 0,
    address_snapshot  JSONB       NOT NULL,
    buyer_note        TEXT,
    payment_deadline  TIMESTAMPTZ NOT NULL,
    paid_at           TIMESTAMPTZ,
    completed_at      TIMESTAMPTZ,
    version           BIGINT      NOT NULL DEFAULT 0,
    created_at        TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at        TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT uq_orders_no UNIQUE (order_no),
    CONSTRAINT uq_orders_idempotency UNIQUE (buyer_id, idempotency_key),
    CONSTRAINT ck_orders_status CHECK (status IN ('AWAITING_PAYMENT', 'PAID', 'FULFILLING', 'SHIPPED',
                                                  'COMPLETED', 'AFTER_SALE', 'REFUNDING', 'REFUNDED', 'CLOSED')),
    CONSTRAINT ck_orders_amount CHECK (subtotal_minor >= 0 AND shipping_minor >= 0
                                       AND discount_minor >= 0 AND total_minor >= 0 AND commission_minor >= 0)
);
CREATE INDEX idx_orders_buyer ON orders.orders (buyer_id, created_at DESC);
CREATE INDEX idx_orders_merchant ON orders.orders (merchant_id, status, created_at DESC);
CREATE INDEX idx_orders_deadline ON orders.orders (payment_deadline) WHERE status = 'AWAITING_PAYMENT';
COMMENT ON TABLE orders.orders IS '订单主表；下单时快照价格与佣金，状态只能通过状态机流转';

CREATE TABLE orders.order_item (
    id                UUID PRIMARY KEY,
    order_id          UUID        NOT NULL REFERENCES orders.orders (id) ON DELETE CASCADE,
    spu_id            UUID        NOT NULL,
    sku_id            UUID        NOT NULL,
    spu_title         TEXT        NOT NULL,
    sku_title         TEXT        NOT NULL,
    sku_attrs         JSONB       NOT NULL DEFAULT '{}'::jsonb,
    image_url         TEXT,
    unit_price_minor  BIGINT      NOT NULL,
    qty               INT         NOT NULL,
    amount_minor      BIGINT      NOT NULL,
    commission_bps    INT         NOT NULL,
    commission_minor  BIGINT      NOT NULL,
    created_at        TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at        TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT uq_order_item_sku UNIQUE (order_id, sku_id),
    CONSTRAINT ck_order_item_qty CHECK (qty BETWEEN 1 AND 99),
    CONSTRAINT ck_order_item_amount CHECK (unit_price_minor > 0 AND amount_minor >= 0 AND commission_bps BETWEEN 0 AND 10000)
);
CREATE INDEX idx_order_item_order ON orders.order_item (order_id);

CREATE TABLE orders.order_status_history (
    id          BIGSERIAL PRIMARY KEY,
    order_id    UUID        NOT NULL REFERENCES orders.orders (id) ON DELETE CASCADE,
    from_status TEXT,
    to_status   TEXT        NOT NULL,
    actor       TEXT        NOT NULL,
    reason      TEXT,
    created_at  TIMESTAMPTZ NOT NULL DEFAULT now()
);
CREATE INDEX idx_order_history_order ON orders.order_status_history (order_id, created_at);

CREATE TABLE orders.order_aftersale (
    id           UUID PRIMARY KEY,
    aftersale_no TEXT        NOT NULL,
    order_id     UUID        NOT NULL REFERENCES orders.orders (id),
    buyer_id     UUID        NOT NULL,
    reason       TEXT        NOT NULL,
    status       TEXT        NOT NULL DEFAULT 'REQUESTED',
    created_at   TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at   TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT uq_aftersale_no UNIQUE (aftersale_no),
    CONSTRAINT uq_aftersale_order UNIQUE (order_id),
    CONSTRAINT ck_aftersale_status CHECK (status IN ('REQUESTED', 'APPROVED', 'REJECTED', 'CLOSED'))
);
CREATE INDEX idx_aftersale_buyer ON orders.order_aftersale (buyer_id, created_at DESC);
COMMENT ON TABLE orders.order_aftersale IS '售后申请单；审批与退款在 Sprint 4 扩展';
