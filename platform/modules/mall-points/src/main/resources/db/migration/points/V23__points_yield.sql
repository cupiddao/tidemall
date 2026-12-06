-- 积分产出：积分专区兑换后按本金每 10 天产出一次，最多 180 天（18 期）
ALTER TABLE points.ledger DROP CONSTRAINT ck_points_ledger_type;
ALTER TABLE points.ledger ADD CONSTRAINT ck_points_ledger_type
    CHECK (type IN ('GRANT', 'REDEEM', 'ADJUST', 'YIELD'));

CREATE TABLE points.setting (
    id                SMALLINT PRIMARY KEY,
    monthly_rate_bps  INT        NOT NULL DEFAULT 0,
    created_at        TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at        TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT ck_points_setting_rate CHECK (monthly_rate_bps >= 0 AND monthly_rate_bps <= 10000)
);
INSERT INTO points.setting (id, monthly_rate_bps) VALUES (1, 0) ON CONFLICT (id) DO NOTHING;
COMMENT ON TABLE points.setting IS '积分域全局设置（单行 id=1）：产出月化率 bps（500 = 5%/月）';

CREATE TABLE points.yield_position (
    id                UUID PRIMARY KEY,
    redemption_id     UUID        NOT NULL UNIQUE REFERENCES points.redemption (id) ON DELETE CASCADE,
    user_id           UUID        NOT NULL REFERENCES identity.app_user (id) ON DELETE CASCADE,
    product_title     TEXT        NOT NULL,
    principal         BIGINT      NOT NULL,
    yield_remainder   BIGINT      NOT NULL DEFAULT 0,
    periods_paid      INT         NOT NULL DEFAULT 0,
    total_yield       BIGINT      NOT NULL DEFAULT 0,
    starts_at         TIMESTAMPTZ NOT NULL,
    next_payout_at    TIMESTAMPTZ NOT NULL,
    ends_at           TIMESTAMPTZ NOT NULL,
    status            TEXT        NOT NULL DEFAULT 'ACTIVE',
    created_at        TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at        TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT ck_points_yield_principal CHECK (principal > 0),
    CONSTRAINT ck_points_yield_periods CHECK (periods_paid >= 0 AND periods_paid <= 18),
    CONSTRAINT ck_points_yield_totals CHECK (total_yield >= 0),
    CONSTRAINT ck_points_yield_status CHECK (status IN ('ACTIVE', 'FINISHED'))
);
CREATE INDEX idx_points_yield_due ON points.yield_position (status, next_payout_at);
CREATE INDEX idx_points_yield_user ON points.yield_position (user_id, created_at DESC);
COMMENT ON TABLE points.yield_position IS '积分产出仓位：兑换即创建，每 10 天按当前月化产出一次，共 18 期（180 天）';
