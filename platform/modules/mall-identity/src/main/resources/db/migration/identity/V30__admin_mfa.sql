-- 平台管理员 TOTP MFA：secret 与恢复码哈希
CREATE TABLE identity.admin_mfa (
    user_id         UUID PRIMARY KEY,
    secret          TEXT        NOT NULL,
    recovery_codes  TEXT        NOT NULL DEFAULT '',
    enabled         BOOLEAN     NOT NULL DEFAULT FALSE,
    last_used_step  BIGINT,
    created_at      TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at      TIMESTAMPTZ NOT NULL DEFAULT now()
);
COMMENT ON TABLE identity.admin_mfa IS '平台管理员 MFA；恢复码仅存 SHA-256 哈希，TOTP 每次成功使用后记录 step 防重放';
