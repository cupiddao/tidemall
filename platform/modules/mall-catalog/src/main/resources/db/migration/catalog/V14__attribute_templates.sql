CREATE TABLE catalog.attribute_template (
    id          UUID PRIMARY KEY,
    category_id UUID,
    name        TEXT   NOT NULL,
    type        TEXT   NOT NULL DEFAULT 'TEXT',
    options     JSONB  NOT NULL DEFAULT '[]'::jsonb,
    required    BOOLEAN NOT NULL DEFAULT false,
    sort        INT    NOT NULL DEFAULT 0,
    status      TEXT   NOT NULL DEFAULT 'ACTIVE',
    created_at  TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at  TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT uq_attribute_template UNIQUE (category_id, name),
    CONSTRAINT ck_attribute_type CHECK (type IN ('TEXT', 'NUMBER', 'SELECT', 'MULTI_SELECT')),
    CONSTRAINT ck_attribute_status CHECK (status IN ('ACTIVE', 'INACTIVE'))
);
CREATE INDEX idx_attribute_category ON catalog.attribute_template (category_id, sort);
COMMENT ON TABLE catalog.attribute_template IS '类目属性模板，用于商品编辑器动态字段';
