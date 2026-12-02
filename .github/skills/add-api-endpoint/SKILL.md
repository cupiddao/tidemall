---
name: add-api-endpoint
description: "契约先行地新增一个 HTTP 接口：先定路径/DTO/错误码/幂等键，再写 Controller + 应用服务 + 测试，并更新 OpenAPI 快照与接口清单。"
disable-model-invocation: true
argument-hint: "接口描述，例如：GET /api/app/v1/merchants/{id} 商户公开信息"
---
为 `${input:endpoint}` 新增接口：

1. **契约**（先写出来给我确认，不要直接写实现）：
   - 方法/路径/权限注解（`@RequireRole` / `@RequireMerchantScope`）
   - 请求 DTO（record + 校验注解）与响应 DTO
   - 错误码（复用现有 `ErrorCode`，缺哪个补哪个）
   - 是否需要 `Idempotency-Key`
   - 是否分页（`page/size/sort`）
2. **实现**：Controller 只做编排 → 调用 `<module>.api` 应用服务 → 返回 `ApiResponse`。
3. **落库/查询**：确认索引覆盖查询条件，避免 N+1（必要时用 `@EntityGraph` 或投影）。
4. **测试**：正常、参数非法、未登录、越权、幂等重复调用。
5. **文档**：更新 [API 约定](../../docs/08-api-conventions.md) 的接口清单，并重新生成 `openapi/*.json` 快照。
6. 运行 `mvn -f platform/pom.xml -pl apps/<app> -am verify`。

禁止：在 Controller 写业务分支、直接注入 Repository、返回 200 表示失败。
