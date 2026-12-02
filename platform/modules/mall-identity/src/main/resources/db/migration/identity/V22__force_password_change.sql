-- v2.0：后台账号管理与强制修改登录密码
ALTER TABLE identity.credential ADD COLUMN must_change_password BOOLEAN NOT NULL DEFAULT false;
COMMENT ON COLUMN identity.credential.must_change_password IS '为 true 时用户下次登录必须修改登录密码（后台重置密码后自动置位）';
