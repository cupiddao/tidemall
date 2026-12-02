CREATE SCHEMA IF NOT EXISTS points;
COMMENT ON SCHEMA points IS '积分域：账户余额、变动流水、积分商品与兑换记录';

CREATE TABLE points.account (
    user_id      UUID PRIMARY KEY REFERENCES identity.app_user (id) ON DELETE CASCADE,
    balance      BIGINT      NOT NULL DEFAULT 0,
    earned_total BIGINT      NOT NULL DEFAULT 0,
    spent_total  BIGINT      NOT NULL DEFAULT 0,
    created_at   TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at   TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT ck_points_account_balance CHECK (balance >= 0),
    CONSTRAINT ck_points_account_totals CHECK (earned_total >= 0 AND spent_total >= 0)
);
COMMENT ON TABLE points.account IS '积分账户；余额与累计发放/消耗冗余，便于列表展示';

CREATE TABLE points.ledger (
    id            UUID PRIMARY KEY,
    user_id       UUID        NOT NULL REFERENCES identity.app_user (id) ON DELETE CASCADE,
    type          TEXT        NOT NULL,
    delta         BIGINT      NOT NULL,
    balance_after BIGINT      NOT NULL,
    ref_type      TEXT,
    ref_id        UUID,
    remark        TEXT,
    created_at    TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at    TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT ck_points_ledger_type CHECK (type IN ('GRANT', 'REDEEM', 'ADJUST')),
    CONSTRAINT ck_points_ledger_delta CHECK (delta <> 0),
    CONSTRAINT ck_points_ledger_balance CHECK (balance_after >= 0)
);
CREATE INDEX idx_points_ledger_user ON points.ledger (user_id, created_at DESC);
COMMENT ON TABLE points.ledger IS '积分流水，delta 带符号；后台发放与前端兑换都写一条';

CREATE TABLE points.product (
    id             UUID PRIMARY KEY,
    title          TEXT        NOT NULL,
    subtitle       TEXT,
    cover_url      TEXT        NOT NULL,
    points_price   BIGINT      NOT NULL,
    stock          INT         NOT NULL DEFAULT 0,
    exchanged      INT         NOT NULL DEFAULT 0,
    per_user_limit INT         NOT NULL DEFAULT 1,
    status         TEXT        NOT NULL DEFAULT 'ACTIVE',
    sort           INT         NOT NULL DEFAULT 0,
    created_at     TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at     TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT ck_points_product_price CHECK (points_price > 0),
    CONSTRAINT ck_points_product_stock CHECK (stock >= 0 AND exchanged >= 0 AND exchanged <= stock),
    CONSTRAINT ck_points_product_limit CHECK (per_user_limit > 0),
    CONSTRAINT ck_points_product_status CHECK (status IN ('ACTIVE', 'INACTIVE'))
);
CREATE INDEX idx_points_product_active ON points.product (status, sort);
COMMENT ON TABLE points.product IS '积分商品，由平台后台发布/下架';

CREATE TABLE points.redemption (
    id            UUID PRIMARY KEY,
    user_id       UUID        NOT NULL REFERENCES identity.app_user (id) ON DELETE CASCADE,
    product_id    UUID        NOT NULL REFERENCES points.product (id),
    product_title TEXT        NOT NULL,
    points_cost   BIGINT      NOT NULL,
    quantity      INT         NOT NULL DEFAULT 1,
    status        TEXT        NOT NULL DEFAULT 'COMPLETED',
    created_at    TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at    TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT ck_points_redemption_cost CHECK (points_cost > 0),
    CONSTRAINT ck_points_redemption_qty CHECK (quantity > 0),
    CONSTRAINT ck_points_redemption_status CHECK (status IN ('COMPLETED', 'CANCELLED'))
);
CREATE INDEX idx_points_redemption_user ON points.redemption (user_id, created_at DESC);
CREATE INDEX idx_points_redemption_product ON points.redemption (product_id);
COMMENT ON TABLE points.redemption IS '兑换记录；product_title 为下单时快照';
