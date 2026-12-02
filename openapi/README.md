# OpenAPI 快照

CI 在构建时从三个 BFF 的 `/v3/api-docs` 导出到这里：

```bash
curl -s http://localhost:8081/v3/api-docs > openapi/app.json
curl -s http://localhost:8082/v3/api-docs > openapi/admin.json
curl -s http://localhost:8083/v3/api-docs > openapi/merchant.json
```

前端执行 `pnpm --dir web gen:api` 生成类型到 `web/packages/shared/src/generated/`。
**不要手改生成文件。** 接口变更导致快照 diff 时，CI 会失败，需要显式提交新的快照。
