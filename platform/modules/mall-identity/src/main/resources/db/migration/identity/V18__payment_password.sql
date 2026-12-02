-- v2.0：积分消费需要校验「支付密码」（6 位数字，独立于登录密码）
CREATE TABLE identity.payment_password (
    user_id         UUID PRIMARY KEY REFERENCES identity.app_user (id) ON DELETE CASCADE,
    password_hash   TEXT        NOT NULL,
    failed_attempts INT         NOT NULL DEFAULT 0,
    locked_until    TIMESTAMPTZ,
    created_at      TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at      TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT ck_payment_password_failed CHECK (failed_attempts >= 0)
);
COMMENT ON TABLE identity.payment_password IS '支付密码（6 位数字），用于积分兑换等站内消费；连续失败 5 次锁定 15 分钟';
