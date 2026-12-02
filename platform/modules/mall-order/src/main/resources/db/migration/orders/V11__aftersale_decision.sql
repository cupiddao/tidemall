ALTER TABLE orders.order_aftersale
    ADD COLUMN decided_by UUID,
    ADD COLUMN decision_note TEXT,
    ADD COLUMN decided_at TIMESTAMPTZ;

COMMENT ON COLUMN orders.order_aftersale.decided_by IS '审批人 user_id；商户或平台';
COMMENT ON COLUMN orders.order_aftersale.decision_note IS '审批备注';
COMMENT ON COLUMN orders.order_aftersale.decided_at IS '审批时间';
