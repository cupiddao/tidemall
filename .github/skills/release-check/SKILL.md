---
name: release-check
description: "发布前检查：跑全量校验、核对迁移与契约、检查支付/对账状态、生成发布说明与回滚方案。"
disable-model-invocation: true
argument-hint: "发布版本号，例如：v0.3.0"
---
为 `${input:version}` 执行发布前检查（逐项给出证据）：

1. 构建与测试：`mvn -f platform/pom.xml verify`、`pnpm --dir web lint && pnpm --dir web test && pnpm --dir web build`、`forge test --root contracts`。
2. 迁移：Flyway `validate` 通过；确认无修改过的历史脚本；检查滚动发布兼容性。
3. 契约：`openapi/*.json` 与代码一致（无未提交 diff）；前端 `pnpm gen:api` 后无 diff。
4. 支付：合约地址/ABI/chainId 与配置一致；对账任务最近一次差异 = 0；暂停开关可用。
5. 安全：`security-auditor` 无 CRITICAL/HIGH 未关闭。
6. 回滚：镜像标签、数据库回滚/向前修复方案、支付降级开关。
7. 输出发布说明（变更、影响面、验证人、已知问题）。

任何一项失败：**阻断发布**，列出归属 Agent 与待办。
