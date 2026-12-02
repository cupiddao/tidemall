ALTER TABLE marketing.coupon_claim DROP CONSTRAINT uq_coupon_claim;

CREATE INDEX idx_coupon_claim_coupon_user ON marketing.coupon_claim (coupon_id, user_id);
COMMENT ON INDEX marketing.idx_coupon_claim_coupon_user IS '每人限领数量由 coupon.per_user_limit 在应用层校验';
