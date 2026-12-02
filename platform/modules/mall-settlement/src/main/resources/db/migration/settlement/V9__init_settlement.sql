CREATE SCHEMA IF NOT EXISTS settlement;

CREATE TABLE settlement.ledger_entry (
    id           UUID PRIMARY KEY,
    merchant_id  UUID        NOT NULL,
    order_id     UUID,
    entry_type   TEXT        NOT NULL,
    amount_minor BIGINT      NOT NULL,
    status       TEXT        NOT NULL,
    available_at TIMESTAMPTZ,
    created_at   TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at   TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT ck_ledger_type CHECK (entry_type IN ('SALE', 'COMMISSION', 'REFUND', 'ADJUSTMENT', 'PAYOUT')),
    CONSTRAINT ck_ledger_status CHECK (status IN ('PENDING', 'AVAILABLE', 'PAID', 'REVERSED')),
    CONSTRAINT ck_ledger_payout_order CHECK (entry_type <> 'PAYOUT' OR order_id IS NULL)
);
CREATE UNIQUE INDEX uq_ledger_order_entry ON settlement.ledger_entry (order_id, entry_type)
    WHERE order_id IS NOT NULL;
CREATE INDEX idx_ledger_merchant ON settlement.ledger_entry (merchant_id, status, created_at DESC);
COMMENT ON TABLE settlement.ledger_entry IS '商户结算账本；金额有符号，PAYOUT 为负';

CREATE TABLE settlement.payout (
    id             UUID PRIMARY KEY,
    payout_no      TEXT        NOT NULL,
    merchant_id    UUID        NOT NULL,
    payout_address TEXT        NOT NULL,
    amount_minor   BIGINT      NOT NULL,
    status         TEXT        NOT NULL DEFAULT 'REQUESTED',
    chain_id       BIGINT,
    tx_hash        TEXT,
    submitted_at   TIMESTAMPTZ,
    confirmed_at   TIMESTAMPTZ,
    version        BIGINT      NOT NULL DEFAULT 0,
    created_at     TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at     TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT uq_payout_no UNIQUE (payout_no),
    CONSTRAINT ck_payout_amount CHECK (amount_minor > 0),
    CONSTRAINT ck_payout_status CHECK (status IN ('REQUESTED', 'SUBMITTED', 'CONFIRMED', 'CANCELLED'))
);
CREATE INDEX idx_payout_merchant ON settlement.payout (merchant_id, status, created_at DESC);
CREATE INDEX idx_payout_tx ON settlement.payout (tx_hash);
CREATE INDEX idx_payout_match ON settlement.payout (payout_address, status, amount_minor);
COMMENT ON TABLE settlement.payout IS '提现批次；Withdrawn 链上事件回填 tx_hash 并确认';
