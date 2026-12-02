---
description: "Use when writing or reviewing Java backend code in platform/ (Spring Boot, JPA, module boundaries, transactions, events, money handling)."
applyTo: "platform/**/*.java"
---
# Java 后端规范

## 包结构（强制）

```
com.tidemall.<module>.api       # 接口 + DTO + 查询模型（其它模块唯一可依赖的包）
com.tidemall.<module>.app       # 应用服务、事务边界、事件发布
com.tidemall.<module>.domain    # 聚合、值对象、仓储接口、状态机
com.tidemall.<module>.infra     # JPA 实现、外部适配器
```

## 事务与事件

- `@Transactional` 仅出现在 `app` 层的应用服务方法上；Controller 与 Repository 不加。
- 需要跨模块异步：本地事务内写 `outbox_event`，由 `OutboxPublisher` 投递；消费端用 `processed_event(event_id)` 去重。
- 禁止在事务内做 RPC/HTTP 调用（链查询、对象存储）；先落库，再由 worker 处理。

## 金额

```java
public record Money(long minor, String currency) {
    public static final String USDT = "USDT";
    public BigInteger toChainAmount(int tokenDecimals) { ... }   // 6 → decimals
}
```

- 任何 `BigDecimal` 只允许出现在展示/汇率换算，不进入订单与账本。
- 取整统一 `RoundingMode.DOWN`，与合约 `amount * bps / 10_000` 对齐。

## 状态机

- 聚合内部 `transition(OrderStatus target, Actor actor)`；非法流转抛 `BizException(ORDER_ILLEGAL_STATE)`。
- 状态更新使用条件更新防并发：`UPDATE orders SET status=? WHERE id=? AND status=?`，影响行数 0 即失败。

## API 层（BFF）

- Controller 只做：鉴权注解、参数校验、调用 `api` 服务、返回 `ApiResponse`。
- 不直接注入 Repository；不写业务分支。
- 请求 DTO 用 `record` + Jakarta Validation；响应 DTO 与领域对象解耦。

## 测试

- 领域逻辑：纯单元测试（无 Spring）。
- 应用服务：`@SpringBootTest` + Testcontainers（PostgreSQL 16 / Redis 7）。
- 模块边界：`@ApplicationModuleTest` 或 ArchUnit 规则必须在 CI 中通过。
