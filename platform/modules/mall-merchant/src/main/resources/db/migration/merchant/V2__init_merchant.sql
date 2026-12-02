CREATE SCHEMA IF NOT EXISTS merchant;

CREATE TABLE merchant.merchant (
    id              UUID PRIMARY KEY,
    owner_user_id   UUID        NOT NULL,
    name            TEXT        NOT NULL,
    slug            TEXT        NOT NULL,
    type            TEXT        NOT NULL,
    status          TEXT        NOT NULL DEFAULT 'PENDING',
    commission_bps  INT         NOT NULL DEFAULT 500,
    payout_address  TEXT        NOT NULL,
    contact_name    TEXT,
    contact_phone   TEXT,
    kyc             JSONB       NOT NULL DEFAULT '{}'::jsonb,
    review_note     TEXT,
    reviewed_by     UUID,
    reviewed_at     TIMESTAMPTZ,
    version         BIGINT      NOT NULL DEFAULT 0,
    created_at      TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at      TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT uq_merchant_slug UNIQUE (slug),
    CONSTRAINT ck_merchant_type CHECK (type IN ('INDIVIDUAL', 'COMPANY')),
    CONSTRAINT ck_merchant_status CHECK (status IN ('PENDING', 'ACTIVE', 'SUSPENDED', 'REJECTED')),
    CONSTRAINT ck_merchant_commission CHECK (commission_bps BETWEEN 0 AND 10000),
    CONSTRAINT ck_merchant_payout_lower CHECK (payout_address = lower(payout_address))
);
CREATE UNIQUE INDEX uq_merchant_payout ON merchant.merchant (payout_address);
CREATE UNIQUE INDEX uq_merchant_owner_live ON merchant.merchant (owner_user_id)
    WHERE status <> 'REJECTED';
CREATE INDEX idx_merchant_status ON merchant.merchant (status, created_at DESC);
COMMENT ON TABLE merchant.merchant IS '商户主体；owner_user_id 指向 identity.app_user，跨模块只读不建外键';

CREATE TABLE merchant.merchant_staff (
    id          UUID PRIMARY KEY,
    merchant_id UUID        NOT NULL REFERENCES merchant.merchant (id) ON DELETE CASCADE,
    user_id     UUID        NOT NULL,
    role        TEXT        NOT NULL,
    status      TEXT        NOT NULL DEFAULT 'ACTIVE',
    created_at  TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at  TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT uq_merchant_staff UNIQUE (merchant_id, user_id),
    CONSTRAINT ck_merchant_staff_role CHECK (role IN ('OWNER', 'OPERATOR', 'FINANCE')),
    CONSTRAINT ck_merchant_staff_status CHECK (status IN ('ACTIVE', 'DISABLED'))
);
CREATE INDEX idx_merchant_staff_user ON merchant.merchant_staff (user_id) WHERE status = 'ACTIVE';
COMMENT ON TABLE merchant.merchant_staff IS '商户成员与作用域；BFF 校验 X-Merchant-Id 时读取';
