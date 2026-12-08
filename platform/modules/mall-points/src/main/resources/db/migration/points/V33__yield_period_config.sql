-- 积分产出周期配置化：默认 10 天，测试环境可通过 env 改成 10 分钟
ALTER TABLE points.yield_position ADD COLUMN period_seconds BIGINT NOT NULL DEFAULT 864000;
ALTER TABLE points.yield_position ADD COLUMN total_periods INT NOT NULL DEFAULT 18;
