-- Append-only audit trail for merchant payout address rotations.
-- Decided by the merchant module (owner signature verification happens in the merchant BFF);
-- no foreign key to identity.app_user, matching the existing cross-module convention.
CREATE TABLE merchant.payout_address_change (
    id          UUID PRIMARY KEY,
    merchant_id UUID        NOT NULL REFERENCES merchant.merchant (id) ON DELETE CASCADE,
    old_address TEXT        NOT NULL,
    new_address TEXT        NOT NULL,
    changed_by  UUID        NOT NULL,
    created_at  TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT ck_payout_change_lower CHECK (old_address = lower(old_address)
        AND new_address = lower(new_address)),
    CONSTRAINT ck_payout_change_diff CHECK (old_address <> new_address)
);

CREATE INDEX idx_payout_change_merchant_created
    ON merchant.payout_address_change (merchant_id, created_at DESC);

COMMENT ON TABLE merchant.payout_address_change IS
    '收款地址变更审计；changed_by 指向 identity.app_user，跨模块只读不建外键';
