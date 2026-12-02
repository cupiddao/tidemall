ALTER TABLE payment.payment_intent
    ADD COLUMN refund_requested_at TIMESTAMPTZ,
    ADD COLUMN refund_tx_hash TEXT,
    ADD COLUMN refunded_at TIMESTAMPTZ;

ALTER TABLE payment.payment_intent
    DROP CONSTRAINT ck_payment_intent_status;

ALTER TABLE payment.payment_intent
    ADD CONSTRAINT ck_payment_intent_status CHECK (status IN ('INITIATED', 'TX_SEEN', 'CONFIRMING',
        'CONFIRMED', 'EXPIRED', 'REORGED', 'UNDERPAID', 'LATE_PAYMENT', 'REFUND_PENDING', 'REFUNDED'));

COMMENT ON COLUMN payment.payment_intent.refund_requested_at IS '发起链上退款的请求时间';
COMMENT ON COLUMN payment.payment_intent.refund_tx_hash IS 'OrderRefunded 事件对应交易哈希';
