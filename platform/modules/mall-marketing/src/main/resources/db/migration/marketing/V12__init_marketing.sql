CREATE SCHEMA IF NOT EXISTS marketing;

CREATE TABLE marketing.banner (
    id         UUID PRIMARY KEY,
    title      TEXT        NOT NULL,
    image_url  TEXT        NOT NULL,
    link_type  TEXT        NOT NULL,
    link_value TEXT,
    sort       INT         NOT NULL DEFAULT 0,
    status     TEXT        NOT NULL DEFAULT 'ACTIVE',
    starts_at  TIMESTAMPTZ,
    ends_at    TIMESTAMPTZ,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT ck_banner_status CHECK (status IN ('ACTIVE', 'INACTIVE')),
    CONSTRAINT ck_banner_window CHECK (starts_at IS NULL OR ends_at IS NULL OR ends_at > starts_at)
);
CREATE INDEX idx_banner_active ON marketing.banner (status, sort);

CREATE TABLE marketing.home_floor (
    id         UUID PRIMARY KEY,
    code       TEXT        NOT NULL,
    title      TEXT        NOT NULL,
    subtitle   TEXT,
    floor_type TEXT        NOT NULL,
    config     JSONB       NOT NULL DEFAULT '{}'::jsonb,
    sort       INT         NOT NULL DEFAULT 0,
    status     TEXT        NOT NULL DEFAULT 'ACTIVE',
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT uq_floor_code UNIQUE (code),
    CONSTRAINT ck_floor_status CHECK (status IN ('ACTIVE', 'INACTIVE'))
);
CREATE INDEX idx_floor_active ON marketing.home_floor (status, sort);

CREATE TABLE marketing.flash_sale (
    id         UUID PRIMARY KEY,
    title      TEXT        NOT NULL,
    starts_at  TIMESTAMPTZ NOT NULL,
    ends_at    TIMESTAMPTZ NOT NULL,
    status     TEXT        NOT NULL DEFAULT 'ACTIVE',
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT ck_flash_sale_status CHECK (status IN ('ACTIVE', 'INACTIVE')),
    CONSTRAINT ck_flash_sale_window CHECK (ends_at > starts_at)
);
CREATE INDEX idx_flash_sale_active ON marketing.flash_sale (status, starts_at, ends_at);

CREATE TABLE marketing.flash_sale_item (
    id                   UUID PRIMARY KEY,
    sale_id              UUID   NOT NULL REFERENCES marketing.flash_sale (id) ON DELETE CASCADE,
    spu_id               UUID   NOT NULL,
    sku_id               UUID   NOT NULL,
    sale_price_minor     BIGINT NOT NULL,
    original_price_minor BIGINT,
    stock                INT    NOT NULL DEFAULT 0,
    sold                 INT    NOT NULL DEFAULT 0,
    sort                 INT    NOT NULL DEFAULT 0,
    created_at           TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at           TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT uq_flash_sale_sku UNIQUE (sale_id, sku_id),
    CONSTRAINT ck_flash_sale_price CHECK (sale_price_minor > 0),
    CONSTRAINT ck_flash_sale_stock CHECK (stock >= 0 AND sold >= 0)
);
CREATE INDEX idx_flash_sale_item_sku ON marketing.flash_sale_item (sku_id);

CREATE TABLE marketing.coupon (
    id                 UUID PRIMARY KEY,
    code               TEXT        NOT NULL,
    name               TEXT        NOT NULL,
    type               TEXT        NOT NULL,
    value              BIGINT      NOT NULL,
    min_spend_minor    BIGINT      NOT NULL DEFAULT 0,
    max_discount_minor BIGINT,
    total              INT         NOT NULL,
    claimed            INT         NOT NULL DEFAULT 0,
    per_user_limit     INT         NOT NULL DEFAULT 1,
    merchant_id        UUID,
    category_id        UUID,
    starts_at          TIMESTAMPTZ NOT NULL,
    ends_at            TIMESTAMPTZ NOT NULL,
    status             TEXT        NOT NULL DEFAULT 'ACTIVE',
    created_at         TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at         TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT uq_coupon_code UNIQUE (code),
    CONSTRAINT ck_coupon_type CHECK (type IN ('FIXED', 'PERCENT')),
    CONSTRAINT ck_coupon_value CHECK (value > 0),
    CONSTRAINT ck_coupon_total CHECK (total > 0 AND claimed >= 0 AND claimed <= total),
    CONSTRAINT ck_coupon_window CHECK (ends_at > starts_at),
    CONSTRAINT ck_coupon_status CHECK (status IN ('ACTIVE', 'INACTIVE'))
);
CREATE INDEX idx_coupon_active ON marketing.coupon (status, starts_at, ends_at);

CREATE TABLE marketing.coupon_claim (
    id         UUID PRIMARY KEY,
    coupon_id  UUID        NOT NULL REFERENCES marketing.coupon (id),
    user_id    UUID        NOT NULL,
    status     TEXT        NOT NULL DEFAULT 'UNUSED',
    order_id   UUID,
    used_at    TIMESTAMPTZ,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT uq_coupon_claim UNIQUE (coupon_id, user_id),
    CONSTRAINT ck_coupon_claim_status CHECK (status IN ('UNUSED', 'USED'))
);
CREATE INDEX idx_coupon_claim_user ON marketing.coupon_claim (user_id, status, created_at DESC);
