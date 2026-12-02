-- v2.0：积分商品支持编辑与逻辑删除（数据库不做物理删除）
ALTER TABLE points.product ADD COLUMN deleted_at TIMESTAMPTZ;
CREATE INDEX idx_points_product_visible ON points.product (status, sort) WHERE deleted_at IS NULL;
COMMENT ON COLUMN points.product.deleted_at IS '逻辑删除时间；非空表示已删除，后台列表与移动端兑换均不再可见';
