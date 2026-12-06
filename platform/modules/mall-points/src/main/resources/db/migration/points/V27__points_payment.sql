-- 订单改为积分支付：流水新增 REFUND
ALTER TABLE points.ledger DROP CONSTRAINT ck_points_ledger_type;
ALTER TABLE points.ledger ADD CONSTRAINT ck_points_ledger_type
    CHECK (type IN ('GRANT', 'REDEEM', 'ADJUST', 'YIELD', 'REFUND'));
