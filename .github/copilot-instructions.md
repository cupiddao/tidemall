# TideMall 工程准则

B2C + C2C 开放式商城：移动端 DApp、平台后台、商户后台；USDT（BSC）计价支付；钱包签名登录；Java + React + PostgreSQL + Docker；模块化单体。

## 先读

- [架构总览](../docs/01-architecture.md) · [项目结构](../docs/02-project-structure.md)
- [数据模型](../docs/03-data-model.md) · [登录与支付](../docs/04-auth-and-payment.md)
- [UI 规范](../docs/05-ui-spec.md) · [API 约定](../docs/08-api-conventions.md)

## 构建与测试

```bash
mvn -f platform/pom.xml verify                     # 后端：单元 + ArchUnit/Modulith 边界校验
mvn -f platform/pom.xml -pl apps/mall-api-mobile -am spring-boot:run
pnpm --dir web install && pnpm --dir web lint && pnpm --dir web test && pnpm --dir web build
forge test --root contracts                        # 合约
docker compose -f infra/docker-compose.yml up -d   # 本地全栈
```

只跑最小必要范围；失败时先看最小用例，再升级到全量。

## 硬性规则

1. **模块边界**：跨模块只能依赖 `<module>.api`；禁止 import 其它模块的 `domain`/`infra`；禁止跨 schema 写表。
2. **金额**：一律 `long` + `*_minor`（USDT 6 位小数）；禁止 `double/float`；与链交互用 `Money.toChainAmount(decimals)`。
3. **迁移**：已合入的 Flyway 脚本只读，改表新增 `V<n+1>__*.sql`；每个模块自有 schema。
4. **链上事件是唯一事实源**：前端回报的 txHash 不可直接改订单状态。
5. **密钥**：任何私钥/助记词不得写入仓库、日志、数据库；`.env*` 只提交 example。
6. **契约先行**：改 API/事件/ABI 前，先更新 `docs/` 与 OpenAPI，再改实现；前端类型由 `pnpm gen:api` 生成。
7. **中文注释只在必要时**：解释「为什么」，不复述代码。

## 代码风格

- Java：record 做 DTO；实体不用 Lombok；构造器注入；`@Transactional` 只在 `app` 层；异常用 `BizException(ErrorCode)`。
- TypeScript：`strict: true`；禁止 `any`（确需时 `unknown` + 收窄）；组件函数式 + 具名导出；样式用设计令牌。
- SQL：小写关键字；表名复数、列名 snake_case；必须写索引与约束。
- Solidity：0.8.24；OpenZeppelin 5；Checks-Effects-Interactions；自定义 error 优于 require 字符串。

## 交付

每次改动包含：实现 + 测试 + 必要文档；结束时给出「改动文件 / 验证命令与结果 / 契约变更」三件事。


