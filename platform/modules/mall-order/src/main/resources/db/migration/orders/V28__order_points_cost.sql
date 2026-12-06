-- 订单改为积分支付：记录本单消耗积分（历史 USDT 订单为 0）
ALTER TABLE orders.orders ADD COLUMN points_cost BIGINT NOT NULL DEFAULT 0;
ALTER TABLE orders.orders ADD CONSTRAINT ck_orders_points_cost CHECK (points_cost >= 0);
