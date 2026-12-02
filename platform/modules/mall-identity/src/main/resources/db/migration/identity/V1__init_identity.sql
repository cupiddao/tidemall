CREATE SCHEMA IF NOT EXISTS identity;

CREATE TABLE identity.app_user (
    id             UUID PRIMARY KEY,
    primary_wallet TEXT        NOT NULL,
    nickname       TEXT,
    avatar_url     TEXT,
    status         TEXT        NOT NULL DEFAULT 'ACTIVE',
    created_at     TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at     TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT uq_app_user_wallet UNIQUE (primary_wallet),
    CONSTRAINT ck_app_user_status CHECK (status IN ('ACTIVE', 'FROZEN', 'CLOSED'))
);
COMMENT ON TABLE identity.app_user IS '钱包即账号，primary_wallet 统一存小写地址';

CREATE TABLE identity.user_role (
    user_id UUID NOT NULL REFERENCES identity.app_user (id) ON DELETE CASCADE,
    role    TEXT NOT NULL,
    PRIMARY KEY (user_id, role),
    CONSTRAINT ck_user_role CHECK (role IN ('BUYER', 'MERCHANT_OWNER', 'MERCHANT_STAFF',
                                            'PLATFORM_ADMIN', 'PLATFORM_FINANCE', 'PLATFORM_SUPPORT'))
);
COMMENT ON TABLE identity.user_role IS 'RBAC 角色；商户作用域由 merchant 模块维护';

CREATE TABLE identity.refresh_token (
    id         UUID PRIMARY KEY,
    user_id    UUID        NOT NULL REFERENCES identity.app_user (id) ON DELETE CASCADE,
    token_hash BYTEA       NOT NULL,
    device_id  TEXT,
    expires_at TIMESTAMPTZ NOT NULL,
    revoked_at TIMESTAMPTZ,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT uq_refresh_token_hash UNIQUE (token_hash)
);
CREATE INDEX idx_refresh_token_user ON identity.refresh_token (user_id) WHERE revoked_at IS NULL;

CREATE TABLE identity.login_audit (
    id         BIGSERIAL PRIMARY KEY,
    user_id    UUID,
    address    TEXT        NOT NULL,
    chain_id   BIGINT      NOT NULL,
    result     TEXT        NOT NULL,
    ip         INET,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now()
);
CREATE INDEX idx_login_audit_addr ON identity.login_audit (address, created_at DESC);
