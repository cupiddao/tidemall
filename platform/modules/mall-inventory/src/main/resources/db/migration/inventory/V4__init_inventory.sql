CREATE SCHEMA IF NOT EXISTS inventory;

CREATE TABLE inventory.stock (
    sku_id     UUID PRIMARY KEY,
    available  INT         NOT NULL DEFAULT 0,
    reserved   INT         NOT NULL DEFAULT 0,
    version    BIGINT      NOT NULL DEFAULT 0,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT ck_stock_available CHECK (available >= 0),
    CONSTRAINT ck_stock_reserved CHECK (reserved >= 0)
);
COMMENT ON TABLE inventory.stock IS '可售库存与预留；扣减使用条件 UPDATE 防超卖';
