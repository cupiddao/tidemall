CREATE SCHEMA IF NOT EXISTS payment;

CREATE TABLE payment.payment_intent (
    id                UUID PRIMARY KEY,
    order_id          UUID        NOT NULL,
    order_no          TEXT        NOT NULL,
    order_key         BYTEA       NOT NULL,
    chain_id          BIGINT      NOT NULL,
    token_address     TEXT        NOT NULL,
    token_decimals    INT         NOT NULL,
    amount_minor      BIGINT      NOT NULL,
    fee_bps           INT         NOT NULL,
    merchant_address  TEXT        NOT NULL,
    payer_address     TEXT,
    status            TEXT        NOT NULL DEFAULT 'INITIATED',
    tx_hash           TEXT,
    block_number      BIGINT,
    block_hash        TEXT,
    log_index         INT,
    confirmations     INT         NOT NULL DEFAULT 0,
    expires_at        TIMESTAMPTZ NOT NULL,
    confirmed_at      TIMESTAMPTZ,
    version           BIGINT      NOT NULL DEFAULT 0,
    created_at        TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at        TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT uq_payment_intent_order UNIQUE (order_id),
    CONSTRAINT uq_payment_intent_key UNIQUE (order_key),
    CONSTRAINT ck_payment_intent_key CHECK (octet_length(order_key) = 32),
    CONSTRAINT ck_payment_intent_amount CHECK (amount_minor > 0),
    CONSTRAINT ck_payment_intent_fee CHECK (fee_bps BETWEEN 0 AND 10000),
    CONSTRAINT ck_payment_intent_conf CHECK (confirmations >= 0),
    CONSTRAINT ck_payment_intent_status CHECK (status IN ('INITIATED', 'TX_SEEN', 'CONFIRMING', 'CONFIRMED',
                                                          'EXPIRED', 'REORGED', 'UNDERPAID', 'LATE_PAYMENT'))
);
CREATE INDEX idx_payment_intent_status ON payment.payment_intent (status, expires_at);
CREATE INDEX idx_payment_intent_tx ON payment.payment_intent (tx_hash);
COMMENT ON TABLE payment.payment_intent IS '支付意图；order_key = keccak256(orderNo|salt)，链上唯一支付键';

CREATE TABLE payment.chain_event (
    id               BIGSERIAL PRIMARY KEY,
    chain_id         BIGINT      NOT NULL,
    block_number     BIGINT      NOT NULL,
    block_hash       TEXT        NOT NULL,
    tx_hash          TEXT        NOT NULL,
    log_index        INT         NOT NULL,
    contract_address TEXT        NOT NULL,
    event_type       TEXT        NOT NULL,
    order_key        BYTEA,
    payload          JSONB       NOT NULL,
    confirmations    INT         NOT NULL DEFAULT 0,
    processed_at     TIMESTAMPTZ,
    created_at       TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT uq_chain_event UNIQUE (chain_id, tx_hash, log_index)
);
CREATE INDEX idx_chain_event_block ON payment.chain_event (chain_id, block_number);
CREATE INDEX idx_chain_event_unprocessed ON payment.chain_event (chain_id, block_number) WHERE processed_at IS NULL;
COMMENT ON TABLE payment.chain_event IS '链上事件唯一事实源；唯一键保证重放幂等';

CREATE TABLE payment.recon_report (
    id                UUID PRIMARY KEY,
    report_date       DATE        NOT NULL,
    chain_id          BIGINT      NOT NULL,
    total_intents     INT         NOT NULL,
    confirmed_intents INT         NOT NULL,
    mismatches        INT         NOT NULL,
    details           JSONB       NOT NULL DEFAULT '[]'::jsonb,
    created_at        TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT uq_recon_report UNIQUE (report_date, chain_id)
);

CREATE TABLE payment.indexer_cursor (
    chain_id            BIGINT PRIMARY KEY,
    last_scanned_block  BIGINT      NOT NULL,
    last_block_hash     TEXT,
    updated_at          TIMESTAMPTZ NOT NULL DEFAULT now()
);
COMMENT ON TABLE payment.indexer_cursor IS 'indexer 扫描游标；用于重启续扫与重组回退';
