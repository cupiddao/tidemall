-- 商城商品积分兑换（仅记录，不走订单/发货），以及积分对 USDT 的兑换比例
ALTER TABLE points.setting ADD COLUMN points_per_usdt INT NOT NULL DEFAULT 100;
ALTER TABLE points.setting ADD CONSTRAINT ck_points_setting_points_per_usdt
    CHECK (points_per_usdt > 0 AND points_per_usdt <= 1000000);
COMMENT ON COLUMN points.setting.points_per_usdt IS '积分兑换比例：1 USDT = N 积分';

CREATE TABLE points.catalog_redemption (
    id               UUID PRIMARY KEY,
    user_id          UUID        NOT NULL REFERENCES identity.app_user (id) ON DELETE CASCADE,
    spu_id           UUID        NOT NULL,
    sku_id           UUID        NOT NULL,
    spu_title        TEXT        NOT NULL,
    sku_title        TEXT        NOT NULL,
    cover_url        TEXT,
    unit_price_minor BIGINT      NOT NULL,
    points_cost      BIGINT      NOT NULL,
    quantity         INT         NOT NULL DEFAULT 1,
    status           TEXT        NOT NULL DEFAULT 'COMPLETED',
    created_at       TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at       TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT ck_points_catalog_redemption_cost CHECK (points_cost > 0),
    CONSTRAINT ck_points_catalog_redemption_qty CHECK (quantity > 0),
    CONSTRAINT ck_points_catalog_redemption_status CHECK (status IN ('COMPLETED', 'CANCELLED'))
);
CREATE INDEX idx_points_catalog_redemption_user ON points.catalog_redemption (user_id, created_at DESC);
COMMENT ON TABLE points.catalog_redemption IS '商城商品积分兑换记录（仅扣积分，不生成订单/不发货）';
