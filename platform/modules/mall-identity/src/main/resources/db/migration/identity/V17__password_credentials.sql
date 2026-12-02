-- v2.0：在钱包签名登录之外支持「账号密码」注册/登录
-- 1) 账号不再强制绑定钱包（钱包登录注册的用户仍有 primary_wallet）
ALTER TABLE identity.app_user
    ALTER COLUMN primary_wallet DROP NOT NULL;
ALTER TABLE identity.app_user
    DROP CONSTRAINT IF EXISTS uq_app_user_wallet;
CREATE UNIQUE INDEX uq_app_user_wallet
    ON identity.app_user (primary_wallet)
    WHERE primary_wallet IS NOT NULL;
COMMENT ON COLUMN identity.app_user.primary_wallet IS '主钱包地址（小写）；纯账号密码注册的用户为 NULL';

-- 2) 账号密码凭证：一个用户至多一条，login_name 统一存小写
CREATE TABLE identity.credential (
    user_id         UUID PRIMARY KEY REFERENCES identity.app_user (id) ON DELETE CASCADE,
    login_name      TEXT        NOT NULL,
    password_hash   TEXT        NOT NULL,
    failed_attempts INT         NOT NULL DEFAULT 0,
    locked_until    TIMESTAMPTZ,
    last_login_at   TIMESTAMPTZ,
    created_at      TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at      TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT ck_credential_login_name CHECK (char_length(login_name) BETWEEN 4 AND 64),
    CONSTRAINT ck_credential_failed CHECK (failed_attempts >= 0)
);
CREATE UNIQUE INDEX uq_credential_login_name ON identity.credential (login_name);
COMMENT ON TABLE identity.credential IS '账号密码登录凭证；连续失败 5 次锁定 15 分钟';
