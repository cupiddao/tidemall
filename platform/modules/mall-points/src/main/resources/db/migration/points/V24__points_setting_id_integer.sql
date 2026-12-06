-- Hibernate 实体使用 Integer 主键，与 V23 的 SMALLINT 对齐
ALTER TABLE points.setting ALTER COLUMN id TYPE INTEGER;
