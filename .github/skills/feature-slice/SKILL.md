---
name: feature-slice
description: "端到端实现一个纵向功能切片（后端模块 → API → 前端页面 → 测试），由 Tech Lead 拆解并分派子 Agent。"
disable-model-invocation: true
argument-hint: "功能描述，例如：首页秒杀楼层"
---
用纵向切片方式实现 `${input:feature}`：

1. **拆解**：列出涉及的模块、表、接口、页面、测试（表格），标出契约变更。
2. **分派**：按 [Agent 分工](../../docs/06-agent-plan.md) 调用子 Agent，顺序：
   data-engineer → backend-core / order-payment → ui-designer（如需）→ 对应前端 Agent → qa-engineer。
3. **契约冻结**：接口与事件定型后再让前端开工；前端不得自造字段。
4. **集成验证**：本地起 compose，走一遍真实链路（含失败路径）。
5. **交付**：输出变更清单、验证结果、未完成项与风险。

要求：每一步都有可验收产物；不允许"只写了一半就交回"。若发现设计缺陷，先停下来更新文档与 ADR。
