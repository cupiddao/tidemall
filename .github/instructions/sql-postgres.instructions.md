---
description: "Use when writing Flyway migrations or SQL for PostgreSQL (schema per module, money columns, indexes, safe migrations)."
applyTo: "platform/**/db/migration/**/*.sql"
---
# PostgreSQL / Flyway 规范

- 每个模块一个 schema，与模块名一致（`orders`、`payment` 等）；脚本内显式 `CREATE SCHEMA IF NOT EXISTS`。
- 命名：表复数 `snake_case`；主键 `id UUID`；时间 `TIMESTAMPTZ`；金额 `BIGINT` + `*_minor` + `currency`。
- 迁移只增不改：已合入的文件禁止编辑；修正用新版本脚本。
- 加列必须可滚动发布：先加可空列 → 回填 → 再加约束；禁止在业务高峰 `ALTER TYPE`。
- 大表加索引用 `CREATE INDEX CONCURRENTLY`（放在独立、非事务脚本中并在文档标注）。
- 外键只在同 schema 内使用；跨模块引用存 UUID，不建外键（保证可拆分）。
- 必须有约束守住不变量：`CHECK (available >= 0)`、`CHECK (amount_minor > 0)`、唯一索引做幂等。
- 软删列 `deleted_at`；账本表只追加，禁止 UPDATE/DELETE 金额字段。
