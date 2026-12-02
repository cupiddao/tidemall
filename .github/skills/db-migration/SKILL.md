---
name: db-migration
description: "为一个数据变更生成 Flyway 迁移（表/索引/约束/回填），并给出兼容性与回滚策略。"
disable-model-invocation: true
argument-hint: "变更内容，例如：优惠券与领取记录表"
---
为 `${input:change}` 设计迁移：

1. 读 [数据模型](../../docs/03-data-model.md) 与相关模块 `domain`，确认聚合边界与不变量。
2. 输出 **diff 表**：表名、列（类型/默认值/可空）、约束、索引、预估行数与增长。
3. 编写 `V<n>__<verb>_<object>.sql`（放在对应模块 `db/migration/<schema>/`）：
   - `CREATE SCHEMA IF NOT EXISTS <schema>;`
   - `COMMENT ON TABLE/COLUMN`
   - 唯一索引承载幂等；`CHECK` 守住不变量
   - 大表索引用 `CREATE INDEX CONCURRENTLY`（独立脚本，注明非事务执行）
4. 给出**两阶段发布**方案（若为破坏性变更）：加列 → 双写/回填 → 切读 → 删旧列。
5. 本地执行验证（`spring-boot:run` 触发 Flyway 或 `flyway migrate`），并附 `EXPLAIN` 摘要。
6. 更新 [数据模型](../../docs/03-data-model.md)。

禁止：修改已合入脚本、跨 schema 外键、金额用 `NUMERIC`（应为 `BIGINT *_minor`）。
