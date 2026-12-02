---
name: module-scaffold
description: "生成后端领域模块骨架（Maven 模块 + api/app/domain/infra 四层 + Flyway 目录 + 模块描述符 + 测试骨架 + 聚合 POM 登记）。Use when 新增一个业务模块、拆分现有模块、或需要统一模块结构时。"
argument-hint: "模块名，例如 mall-refund"
---
# 模块脚手架

## 何时使用

- 需要一个全新的后端领域模块（例如 `mall-refund`）。
- 需要把一个大模块拆成两个，且保持依赖方向正确。
- 需要检查现有模块是否符合统一结构。

## 前置

读 [架构](../../../docs/01-architecture.md) 的「分层」与「依赖规则」，以及一个现成范例
`platform/modules/mall-identity`。

## 步骤

1. **确认边界**
   - 模块名 = schema 名 = Maven artifact 后缀（`mall-<domain>`）。
   - 写下 3 条以内的不变量（例如「一个 orderKey 只能支付一次」）。
   - 列出它依赖的其它模块 `api`（仅 `api`）。

2. **生成目录**

```bash
MODULE=mall-refund          # 修改这里
ROOT=platform/modules/$MODULE
mkdir -p $ROOT/src/main/java/com/tidemall/${MODULE#mall-}/\{api,app,domain,infra\}
mkdir -p $ROOT/src/main/resources/db/migration/${MODULE#mall-}
mkdir -p $ROOT/src/test/java/com/tidemall/${MODULE#mall-}
```

3. **套用模板**
   - [module-pom.xml](./assets/module-pom.xml) → `$ROOT/pom.xml`（替换 `__MODULE__`、`__SCHEMA__`）
   - [package-info.java](./assets/package-info.java) → `src/main/java/.../package-info.java`
   - [ModuleApi.java](./assets/ModuleApi.java) → `api/`
   - [ApplicationService.java](./assets/ApplicationService.java) → `app/`
   - [Repository.java](./assets/Repository.java) → `domain/`

4. **登记**
   - 在 `platform/modules/pom.xml` 的 `<modules>` 加一行。
   - 若被 BFF 使用，在对应 `apps/*/pom.xml` 加依赖。

5. **迁移**
   - `V1__init_<table>.sql`，首行 `CREATE SCHEMA IF NOT EXISTS <schema>;`
   - 约束优先：`CHECK`、`UNIQUE`、`NOT NULL`；金额 `BIGINT *_minor`。

6. **测试**
   - 领域单测（无 Spring）。
   - `@ApplicationModuleTest` 验证模块可独立启动。
   - `ApplicationModules.of(MallApplication.class).verify()` 必须在 CI 中通过。

7. **验证**

```bash
mvn -f platform/pom.xml -pl modules/$MODULE -am test
mvn -f platform/pom.xml verify
```

## 检查清单

- [ ] 没有任何 `import com.tidemall.<other>.domain|infra`
- [ ] `@Transactional` 只在 `app` 层
- [ ] 金额字段全部 `long *_minor`
- [ ] 事件通过 outbox，不直接调用其它模块的写服务做跨事务
- [ ] 迁移可重复执行（`IF NOT EXISTS`）且不改历史文件
- [ ] 模块在 `docs/02-project-structure.md` 中出现

## 反模式

- 在 `api` 包里放实体或 JPA 注解 → 破坏边界。
- 模块直接读其它模块的表做业务写入 → 拆分时会断裂。
- 用 `@ComponentScan` 跨模块扫描 → 隐式耦合。
