-- v2.0：每个用户拥有唯一邀请码，注册时可绑定上级（邀请人）
ALTER TABLE identity.app_user ADD COLUMN invite_code TEXT;
ALTER TABLE identity.app_user ADD COLUMN referrer_id UUID REFERENCES identity.app_user (id);
ALTER TABLE identity.app_user ADD COLUMN invited_at TIMESTAMPTZ;

-- 存量用户回填：由 UUID 派生的 10 位十六进制码，保证确定性
UPDATE identity.app_user
SET invite_code = upper(substr(md5(id::text), 1, 10))
WHERE invite_code IS NULL;

ALTER TABLE identity.app_user ALTER COLUMN invite_code SET NOT NULL;
CREATE UNIQUE INDEX uq_app_user_invite_code ON identity.app_user (invite_code);
CREATE INDEX idx_app_user_referrer ON identity.app_user (referrer_id);
COMMENT ON COLUMN identity.app_user.invite_code IS '邀请码（10 位大写十六进制），注册时可用于绑定上级';
COMMENT ON COLUMN identity.app_user.referrer_id IS '邀请人（上级）用户 ID，注册时绑定，之后不可更改';
