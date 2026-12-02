CREATE SCHEMA IF NOT EXISTS cart;

CREATE TABLE cart.cart_item (
    id         UUID PRIMARY KEY,
    buyer_id   UUID        NOT NULL,
    sku_id     UUID        NOT NULL,
    qty        INT         NOT NULL,
    selected   BOOLEAN     NOT NULL DEFAULT TRUE,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT uq_cart_buyer_sku UNIQUE (buyer_id, sku_id),
    CONSTRAINT ck_cart_qty CHECK (qty BETWEEN 1 AND 99)
);
CREATE INDEX idx_cart_buyer ON cart.cart_item (buyer_id, created_at DESC);
COMMENT ON TABLE cart.cart_item IS '购物车只存 sku 与数量，价格/标题在读取时取 catalog 当前值';
