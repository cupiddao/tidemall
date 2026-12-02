CREATE SCHEMA IF NOT EXISTS fulfillment;

CREATE TABLE fulfillment.shipment (
    id           UUID PRIMARY KEY,
    shipment_no  TEXT        NOT NULL,
    order_id     UUID        NOT NULL,
    merchant_id  UUID        NOT NULL,
    carrier      TEXT        NOT NULL,
    tracking_no  TEXT        NOT NULL,
    status       TEXT        NOT NULL DEFAULT 'SHIPPED',
    shipped_at   TIMESTAMPTZ NOT NULL DEFAULT now(),
    delivered_at TIMESTAMPTZ,
    version      BIGINT      NOT NULL DEFAULT 0,
    created_at   TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at   TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT uq_shipment_no UNIQUE (shipment_no),
    CONSTRAINT uq_shipment_order UNIQUE (order_id),
    CONSTRAINT ck_shipment_status CHECK (status IN ('SHIPPED', 'DELIVERED'))
);
CREATE INDEX idx_shipment_merchant ON fulfillment.shipment (merchant_id, created_at DESC);
CREATE INDEX idx_shipment_due ON fulfillment.shipment (status, shipped_at);
COMMENT ON TABLE fulfillment.shipment IS '物流单；一单一发货，确认收货/超时后标记 DELIVERED';
