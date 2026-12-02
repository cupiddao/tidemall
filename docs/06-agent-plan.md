# 06 · Agent 分工与协作协议

13 个 Agent 定义文件位于 `.github/agents/`，拷入任意 VS Code 工作区的 `.github/agents/` 即可被识别
（也可放到用户级 `~/Library/Application Support/Code/User/prompts/` 之外的 agent 目录，按 VS Code 版本为准）。

## 1. 组织图

```mermaid
flowchart TD
  TL[tech-lead<br/>架构 / 拆解 / 验收]

  TL --> BC[backend-core<br/>identity·merchant·catalog·inventory]
  TL --> OP[order-payment<br/>cart·order·payment·settlement]
  TL --> CE[chain-engineer<br/>Solidity·indexer·签名]
  TL --> DE[data-engineer<br/>Flyway·索引·种子数据]
  TL --> UD[ui-designer<br/>令牌·页面规范·走查]
  TL --> DO[devops<br/>Docker·CI·监控]

  BC --> OP
  CE --> OP
  DE --> BC
  DE --> OP
  UD --> MA[mobile-app]
  UD --> CA[console-admin]
  UD --> CM[console-merchant]

  MA --> QA[qa-engineer]
  CA --> QA
  CM --> QA
  OP --> QA
  CE --> QA

  QA --> SEC[security-auditor]
  SEC --> DW[docs-writer]
  QA --> DW
```

## 2. Agent 名册

| Agent | 一句话职责 | 拥有目录（写权限） | 不可做 |
| --- | --- | --- | --- |
| `tech-lead` | 需求拆解、ADR、跨模块契约、验收 | `docs/`、根配置、跨模块接口评审 | 不直接写业务实现 |
| `backend-core` | 账号/商户/商品/库存/营销域 | `platform/modules/mall-{identity,merchant,catalog,inventory,pricing,marketing,review}` | 不碰订单与支付状态机 |
| `order-payment` | 购物车/订单/支付/结算/履约 | `platform/modules/mall-{cart,order,payment,settlement,fulfillment}` | 不改合约 ABI、不改已合入迁移 |
| `chain-engineer` | 合约、链监听、钱包签名校验 | `contracts/`、`platform/apps/mall-chain-indexer`、`platform/libs/mall-common-security` | 不写业务页面 |
| `data-engineer` | 表结构、迁移、索引、性能 | `**/db/migration/**`、`docs/03-data-model.md` | 不写 Java 业务逻辑 |
| `ui-designer` | 设计令牌、页面规范、视觉走查 | `web/packages/ui/`、`docs/05-ui-spec.md` | 不写业务逻辑 |
| `mobile-app` | 移动端 DApp/PWA | `web/apps/mobile/` | 不改后端接口 |
| `console-admin` | 平台后台 | `web/apps/admin/` | 不改商户端 |
| `console-merchant` | 商户后台 | `web/apps/merchant/` | 不改平台端 |
| `devops` | Compose/CI/Nginx/监控/密钥注入 | `infra/`、`.github/workflows/`、`scripts/` | 不改业务代码 |
| `qa-engineer` | 测试策略、Testcontainers、Playwright | `platform/**/src/test`、`web/**/e2e` | 不「顺手」改产品代码（发现 bug 交回对应 Agent） |
| `security-auditor` | 威胁建模、支付/密钥/越权审计（只读） | 无（只读，产出报告） | 不直接改代码 |
| `docs-writer` | OpenAPI、README、运维手册、ADR | `docs/`、`**/README.md`、`openapi/` | 不改实现 |

## 3. 归属矩阵（按目录）

```
platform/libs/**                      → tech-lead（跨域公共库）
platform/modules/mall-identity/**     → backend-core
platform/modules/mall-merchant/**     → backend-core
platform/modules/mall-catalog/**      → backend-core
platform/modules/mall-inventory/**    → backend-core
platform/modules/mall-pricing/**      → backend-core
platform/modules/mall-cart/**         → order-payment
platform/modules/mall-order/**        → order-payment
platform/modules/mall-payment/**      → order-payment（链上部分与 chain-engineer 结对）
platform/modules/mall-settlement/**   → order-payment
platform/modules/mall-fulfillment/**  → order-payment
platform/modules/mall-marketing/**    → backend-core
platform/modules/mall-review/**       → backend-core
platform/modules/mall-notification/** → backend-core
platform/modules/mall-audit/**        → backend-core / security-auditor 评审
platform/apps/mall-api-mobile/**      → 对应 BFF 的域主（identity→backend-core，order→order-payment）
platform/apps/mall-chain-indexer/**   → chain-engineer
contracts/**                          → chain-engineer
web/apps/mobile/**                    → mobile-app
web/apps/admin/**                     → console-admin
web/apps/merchant/**                  → console-merchant
web/packages/shared/**                → tech-lead（接口契约）
infra/**  .github/workflows/**         → devops
```

## 4. 交接协议

每个 Agent 完成任务后必须输出固定结构：

```markdown
## 完成内容
- <改动点，含文件路径>

## 契约变更
- API: <method path>（无则写「无」）
- 事件: <EventName>(fields)
- 数据库: <module>/V<n>__<desc>.sql
- 合约: <function/event>（无则写「无」）

## 验证
- <执行的命令 + 结果>

## 交回 / 下一步
- 交给: <agent 名>
- 待办: <具体一条>
```

**硬规则**
1. 跨模块契约（API/事件/表）变更前，先在 `docs/` 里列 diff，并 @ `tech-lead` 复核。
2. 任何 ABI 变更 → `chain-engineer` 更新 `web/packages/shared/src/chain/abi.ts` + `docs/04`，由 `order-payment` 适配。
3. 已合入的 Flyway 脚本只读；改表必须新增 `V<n+1>`。
4. 前端不得自造接口：先由后端 Agent 更新 OpenAPI，再 `pnpm gen:api`。
5. `security-auditor` 的 CRITICAL/HIGH 未关闭，`qa-engineer` 不得签署发布。

## 5. 典型协作剧本

### 剧本 A：新增「优惠券」
1. `tech-lead` 拆解 → 影响 `pricing` / `order` / `admin` / `mobile`，写契约草案。
2. `data-engineer` 建 `pricing.coupon*` 迁移。
3. `backend-core` 实现 `PricingApi.quote()` 与领券接口。
4. `order-payment` 在下单时调用 `quote()` 并快照优惠。
5. `console-admin` 做券管理页；`mobile-app` 做领券中心与结算页展示。
6. `qa-engineer` 覆盖「并发领券 / 过期券 / 叠加规则」；`security-auditor` 复核越权与刷券。

### 剧本 B：切换收款合约版本
1. `chain-engineer` 部署 v2（新增事件字段）→ 更新 ABI + 部署地址配置。
2. `order-payment` 适配 indexer 事件解析与状态机。
3. `data-engineer` 新增 `payment.schema_version` 列。
4. `qa-engineer` 用 Anvil fork 主网跑回归；`devops` 灰度切换 RPC/地址。

## 6. 使用建议

| 目标 | 提示词示例 |
| --- | --- |
| 启动一个模块 | `@backend-core 按 docs/02 与 docs/03 完成 mall-catalog 的类目与 SPU/SKU 读写，含 Flyway 与测试` |
| 端到端支付 | `@order-payment 实现 下单→支付意图→indexer 确认→订单 PAID 的闭环，使用 Anvil 集成测试` |
| 前端页面 | `@mobile-app 按 docs/05 的 M02/M05/M09 实现首页、详情、支付页，使用 mock API` |
| 发布前 | `@qa-engineer 跑全量回归并输出报告` → `@security-auditor 审计本次 diff` |
