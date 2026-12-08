-- 对外可读的递增用户 ID，从 20000 开始
CREATE SEQUENCE IF NOT EXISTS identity.app_user_no_seq START WITH 20000;

ALTER TABLE identity.app_user ADD COLUMN user_no BIGINT;

WITH ordered AS (
    SELECT id, row_number() OVER (ORDER BY created_at, id) AS rn FROM identity.app_user
)
UPDATE identity.app_user u
SET user_no = s.next_no
FROM (SELECT id, 19999 + rn AS next_no FROM ordered) s
WHERE u.id = s.id;

ALTER TABLE identity.app_user ALTER COLUMN user_no SET DEFAULT nextval('identity.app_user_no_seq');
ALTER SEQUENCE identity.app_user_no_seq OWNED BY identity.app_user.user_no;
ALTER TABLE identity.app_user ALTER COLUMN user_no SET NOT NULL;
ALTER TABLE identity.app_user ADD CONSTRAINT uq_app_user_no UNIQUE (user_no);
COMMENT ON COLUMN identity.app_user.user_no IS '对外展示的用户唯一 ID，自增起始 20000';
