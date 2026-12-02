---
name: scaffold-module
description: "生成一个新的后端领域模块骨架（Maven 模块、四层包结构、模块描述符、Flyway 目录、ArchUnit/Modulith 测试、注册到 modules 聚合 POM）。"
disable-model-invocation: true
argument-hint: "模块名与职责，例如：mall-refund 售后模块"
---
按以下步骤创建模块 `${input:module}`：

1. 阅读 [项目结构](../../docs/02-project-structure.md) 与相邻模块（推荐参照 `platform/modules/mall-identity`）。
2. 生成目录：

```
platform/modules/${input:module}/
├── pom.xml                              # 依赖 mall-common-*、父 POM
└── src/
    ├── main/java/com/tidemall/${input:module}/
    │   ├── api/          （接口 + DTO + 查询模型）
    │   ├── app/          （应用服务，@Transactional）
    │   ├── domain/       （聚合、值对象、仓储接口、状态枚举）
    │   ├── infra/        （JPA 仓储实现、外部适配器）
    │   └── package-info.java   @ApplicationModule(displayName="...")
    ├── main/resources/db/migration/${input:schema}/
    │   └── V1__init_${input:module}.sql
    └── test/java/...      （领域单测 + @ApplicationModuleTest）
```

3. 在 `platform/modules/pom.xml` 的 `<modules>` 中登记。
4. 若模块被某个 BFF 使用，在该 app 的 `pom.xml` 添加依赖。
5. 生成一个最小可运行的 `XxxApi`（1 个查询方法）+ 实现 + 单测，确保能编译。
6. 运行 `mvn -f platform/pom.xml -pl modules/${input:module} -am test` 并汇报。

约束：不复制粘贴其它模块的实体；不跨模块引用 `domain`；金额字段用 `*_minor: long`。
