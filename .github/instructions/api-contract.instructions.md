---
description: "Use when adding or changing HTTP endpoints, request/response DTOs, error codes or OpenAPI contracts in the BFF apps."
applyTo: ["platform/apps/**/*Controller.java", "platform/apps/**/dto/**/*.java"]
---
# API 契约规范

- 路径前缀：`/api/app/v1`、`/api/admin/v1`、`/api/merchant/v1`；破坏性变更升版本，不原地改语义。
- 统一包络 `ApiResponse<T>{code,message,data,traceId}`；错误用 `BizException(ErrorCode)`，禁止返回 200 + 业务失败。
- 金额字段命名 `*Minor` 并以字符串序列化；时间 ISO-8601 UTC。
- 列表分页 `page/size/sort`，返回 `items/page/size/total/hasNext`；`size ≤ 100`。
- 写接口支持 `Idempotency-Key`；下单、支付意图、退款必须实现。
- 每个接口在 `docs/08-api-conventions.md` 的清单中登记；springdoc 注解写清 `summary` 与错误码。
- 前端类型只从生成的 OpenAPI 客户端派生；契约变更需在同一次提交中更新 `openapi/*.json` 快照。
