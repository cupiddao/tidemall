CREATE SCHEMA IF NOT EXISTS catalog;

CREATE TABLE catalog.category (
    id         UUID PRIMARY KEY,
    parent_id  UUID REFERENCES catalog.category (id),
    name       TEXT        NOT NULL,
    icon_url   TEXT,
    sort       INT         NOT NULL DEFAULT 0,
    level      SMALLINT    NOT NULL,
    path       TEXT        NOT NULL,
    status     TEXT        NOT NULL DEFAULT 'ACTIVE',
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT ck_category_level CHECK (level BETWEEN 1 AND 3),
    CONSTRAINT ck_category_status CHECK (status IN ('ACTIVE', 'DISABLED'))
);
CREATE INDEX idx_category_parent ON catalog.category (parent_id, sort);
CREATE INDEX idx_category_path ON catalog.category (path text_pattern_ops);
CREATE UNIQUE INDEX uq_category_sibling_name
    ON catalog.category (COALESCE(parent_id, '00000000-0000-0000-0000-000000000000'::uuid), lower(name));
COMMENT ON TABLE catalog.category IS '类目树；path 为 id 以 / 连接，便于子树前缀查询';

CREATE TABLE catalog.spu (
    id            UUID PRIMARY KEY,
    merchant_id   UUID        NOT NULL,
    category_id   UUID        NOT NULL REFERENCES catalog.category (id),
    title         TEXT        NOT NULL,
    subtitle      TEXT,
    description   TEXT,
    cover_url     TEXT,
    status        TEXT        NOT NULL DEFAULT 'DRAFT',
    attrs         JSONB       NOT NULL DEFAULT '{}'::jsonb,
    reject_reason TEXT,
    version       BIGINT      NOT NULL DEFAULT 0,
    search_tsv    TSVECTOR GENERATED ALWAYS AS (
                      to_tsvector('simple', coalesce(title, '') || ' ' || coalesce(subtitle, ''))
                  ) STORED,
    created_at    TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at    TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT ck_spu_status CHECK (status IN ('DRAFT', 'PENDING', 'ON_SALE', 'OFF_SALE', 'REJECTED'))
);
CREATE INDEX idx_spu_search ON catalog.spu USING GIN (search_tsv);
CREATE INDEX idx_spu_list ON catalog.spu (status, category_id, created_at DESC);
CREATE INDEX idx_spu_merchant ON catalog.spu (merchant_id, status, created_at DESC);
COMMENT ON TABLE catalog.spu IS '标准商品单元；merchant_id 指向 merchant.merchant，不建跨 schema 外键';

CREATE TABLE catalog.sku (
    id                   UUID PRIMARY KEY,
    spu_id               UUID        NOT NULL REFERENCES catalog.spu (id) ON DELETE CASCADE,
    sku_code             TEXT        NOT NULL,
    title                TEXT        NOT NULL,
    attrs                JSONB       NOT NULL DEFAULT '{}'::jsonb,
    image_url            TEXT,
    price_minor          BIGINT      NOT NULL,
    original_price_minor BIGINT,
    status               TEXT        NOT NULL DEFAULT 'ACTIVE',
    created_at           TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at           TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT ck_sku_price CHECK (price_minor > 0),
    CONSTRAINT ck_sku_original_price CHECK (original_price_minor IS NULL OR original_price_minor >= price_minor),
    CONSTRAINT ck_sku_status CHECK (status IN ('ACTIVE', 'DISABLED'))
);
CREATE UNIQUE INDEX uq_sku_code ON catalog.sku (spu_id, lower(sku_code));
CREATE INDEX idx_sku_spu ON catalog.sku (spu_id);
COMMENT ON TABLE catalog.sku IS 'SKU 价格单位 USDT minor（6 位小数），库存由 inventory 模块维护';
