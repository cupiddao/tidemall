# 07 · 开发计划（MVP 14 周）

## 1. 里程碑

| 里程碑 | 周 | 交付物 | 验收口径 |
| --- | --- | --- | --- |
| M0 可运行骨架 | W1 | compose 起全套、identity 钱包登录可跑、CI 绿 | 本地 `docker compose up` 后能完成一次签名登录 |
| M1 商品域 | W3 | 商户入驻、类目/SPU/SKU、库存、移动端浏览 | 后台建品 → 移动端可见可搜 |
| M2 交易域 | W5 | 购物车、下单、库存锁定、超时关单 | 下单→15 分钟关单全链路自动化测试通过 |
| M3 支付闭环 | W7 | 合约上测试网、indexer、支付确认、对账 v1 | 测试网真实 USDT 支付 → 订单 PAID → 对账 0 差异 |
| M4 履约结算 | W9 | 发货、确认收货、售后、账本、提现 | 商户侧可提现，退款原路可回 |
| M5 体验与运营 | W11 | 首页 CMS、秒杀、优惠券、三端 UI 走查 | UI 规范逐页对齐，Lighthouse ≥ 85 |
| M6 上线 | W13 | 压测、安全审计、灰度、运维手册 | 无 CRITICAL/HIGH 未关闭；SLO 达标 |

## 2. 迭代排期

### Sprint 0（W1）· 工程基建 — `tech-lead` + `devops` + `chain-engineer`
- [x] 仓库骨架、Maven/pnpm workspace、Docker Compose、CI
- [x] 设计文档与 Agent 定义
- [x] 环境变量与密钥注入规范、日志/TraceId、统一响应与异常
- [x] `identity` 登录链路打通（nonce → 签名 → JWT → refresh 轮换）
- **DoD**：`mvn verify` + `pnpm build` 绿；本地一键起停；登录 e2e 通过

### Sprint 1（W2–W3）· 账号 / 商户 / 商品 — `backend-core` + `data-engineer` + `console-*`
- [x] 后端：商户入驻与审核、成员作用域校验（merchant 模块）
- [x] 后端：类目树、SPU/SKU 生命周期、公共搜索（PG tsvector + 前缀回退）与详情（catalog 模块）
- [x] 后端：库存初始化 / 调整 / 预留 / 释放 / 扣减（inventory 模块）
- [x] 属性模板、媒体上传（MinIO，`STORAGE_ENABLED` 控制）
- [x] 平台后台：商户审核、类目、商品审核、属性模板；商户后台：商品编辑器与库存
- [x] 移动端：首页、搜索、详情接入真实接口（分类入口已隐藏）
- **DoD**：后台建品到移动端可见 < 5 分钟；权限越权用例全部拒绝

### Sprint 2（W4–W5）· 交易主链路 — `order-payment` + `data-engineer`
- [x] 购物车、结算试算（抽佣快照）、下单幂等、库存预留/释放
- [x] 订单状态机、超时关单（worker + 悲观锁）、订单查询
- [x] 售后申请入口（仅建单）
- [x] 移动端购物车 / 结算 / 订单列表接入（链上支付待 Sprint 3）
- **DoD**：并发 200 下单无超卖；状态机非法流转 100% 拒绝

### Sprint 3（W6–W7）· USDT 支付闭环 — `chain-engineer` + `order-payment`
- [x] `MallPaymentRouter` v1（分账/托管/退款/提现）+ Foundry 测试
- [x] `mall-chain-indexer`：getLogs、确认数、重组回滚、幂等入库
- [x] 支付意图 API、前端 approve+pay 流程、支付结果轮询
- [x] 对账任务 v1（T+1 差异报告）
- [ ] 测试网部署与 50 笔真实支付验证
- **DoD**：测试网 50 笔随机金额支付，确认准确率 100%，对账差异 0（待测试网部署后执行）

### Sprint 4（W8–W9）· 履约 / 售后 / 结算 — `order-payment` + `console-merchant`
- [x] 发货、物流单、确认收货、自动完成（7 天）
- [x] 售后审批、链上退款、反向账本
- [x] 结算账本（PENDING→AVAILABLE）、提现批次与链上 tx 回填
- [x] 商户后台：订单发货、售后处理、结算账本与提现
- **DoD**：本地模拟链 10 笔退款全部原路到账；商户可提现且金额 = 账本汇总（测试网真实退款待部署后复验）

### Sprint 5（W10–W11）· 体验与运营 — `ui-designer` + 三端前端
- [x] 首页楼层 CMS、Banner、秒杀场次、优惠券
- [x] 三端 UI：移动端首页/领券/结算优惠券、商户后台、平台营销 CMS
- [x] 性能：路由懒加载、图片懒加载、首页接口聚合、PWA 离线壳
- [x] 图片 CDN 代码支持（`VITE_CDN_BASE_URL`，域名由部署注入）
- [x] 移动端视觉升级：暖色渐变首屏、5 列金刚区、新人券条、秒杀进度、瀑布流商品卡、渐变 TabBar、商品详情圆角主图
- [x] Lighthouse 实测与 LCP 优化回归（移动端生产构建：Perf 98 / LCP 2.3s / CLS 0，4G 模拟）
- **DoD**：Lighthouse Performance ≥ 85，首屏 LCP < 2.5s（4G 模拟，本地生产构建实测通过）

### Sprint 6（W12–W13）· 质量与上线 — `qa-engineer` + `security-auditor` + `devops`
- [x] 全量回归：`mvn verify` 211 tests、`pnpm lint/test/build`、本地端到端脚本
- [x] Testcontainers（Postgres/Redis 冒烟）+ Playwright（19 条核心链路）+ Anvil 本地合约支付回归
- [x] 安全审计：越权、签名重放、金额精度、合约重入/权限、密钥管理（6 项发现已修复）
- [x] 查询压测：`k6` 987 req/s（约 1000 QPS 目标）、p95 1.59ms、失败 0
- [ ] 下单 300 TPS 预发压测、限流与熔断演练
- [x] 商户入驻审核、商户后台状态门禁（移动端申请入口已移除，由平台侧处理）
- [x] 平台后台订单查询、售后仲裁、对账/支付/账本/提现只读视图与提现取消
- [x] 平台后台商品审核/属性模板按需检索、商户佣金灵活设置（同步链上费率）
- [x] 平台订单按买家钱包查询；财务对账/支付/账本/提现支持时间范围查询与 CSV 导出
- [x] 对账按 UTC 日窗口统计且可幂等重跑；类目子树检索与叶子类目约束
- [x] 商户订单工作台：服务端分页/状态筛选/订单号搜索/物流查询/详情/发货；移动端结算幂等与购物车按量扣减
- [x] 退款事件 chain/router/payer/status 校验与索引器失败重试；refresh token 原子轮换；owner 签名收款地址轮换
- [x] 灰度/回滚预案与值班手册：`docs/09-runbook.md`、`docs/10-release.md`、`scripts/rollback.sh`
- [ ] 5% → 50% → 100% 预发灰度演练
- **DoD**：SLO 达标、无 CRITICAL/HIGH、回滚 < 10 分钟（本地流程就绪，待预发演练）

### W14 · Buffer
- 缺陷修复、数据修复工具、上线复盘

## 3. 并行度与人力映射（Agent 视角）

| 周 | 主 Agent | 并行 Agent |
| --- | --- | --- |
| W1 | `devops` | `tech-lead`、`backend-core`(identity) |
| W2–3 | `backend-core` | `console-admin`、`console-merchant`、`mobile-app`、`data-engineer` |
| W4–5 | `order-payment` | `mobile-app`(购物车/结算)、`qa-engineer` |
| W6–7 | `chain-engineer` | `order-payment`、`mobile-app`(支付页)、`devops` |
| W8–9 | `order-payment` | `console-merchant`、`mobile-app`(订单/售后) |
| W10–11 | `ui-designer` | 三端前端、`backend-core`(营销) |
| W12–13 | `qa-engineer` | `security-auditor`、`devops`、`docs-writer` |

## 4. 风险与应对

| 风险 | 影响 | 应对 |
| --- | --- | --- |
| BSC RPC 不稳定 | 支付确认延迟 | 多 RPC 主备 + 确认降级 + 告警 |
| USDT 精度（18 位）与业务 6 位不一致 | 金额错 10^12 | 统一 `chainAmount` 换算工具 + 单测 + 启动校验 |
| 链下链上双写不一致 | 资损 | Outbox + 幂等键 + 每日对账 + 人工冲正流程 |
| 合约漏洞 | 资损/被盗 | OpenZeppelin + Foundry 全路径测试 + 第三方审计 + 多签 + 限额熔断 |
| 商户恶意不发货 | 客诉 | 托管释放延迟 + 仲裁退款 + 保证金/信用分 |
| 前端钱包碎片化 | 支付转化低 | WalletConnect + 注入钱包 + 一键切链 + 明确错误文案 |
| 模块边界腐化 | 维护成本 | Spring Modulith/ArchUnit 在 CI 中强制验证 |

## 5. 发布检查单（Release Gate）

- [x] `mvn verify`、`pnpm lint && pnpm test && pnpm build` 全绿
- [x] `forge test` 全绿（11 passed），合约地址与 ABI 版本匹配
- [x] Flyway `validate` 通过，迁移可向前兼容（滚动发布期间旧代码可读新表）
- [x] OpenAPI 与前端类型同步（`scripts/export-openapi.sh` + `pnpm gen:api`，CI 无 diff）
- [x] 对账差异 = 0（本地模拟链验证）
- [x] 安全审计无 CRITICAL/HIGH（6 项发现已修复）
- [x] 回滚脚本与开关（支付暂停、下单降级）已就绪（`scripts/rollback.sh`、`PAYMENT_ENABLED`、`ORDER_ENABLED`）

## 6. v2.0 增量（积分域）

| 能力 | 状态 | 验收口径 |
| --- | --- | --- |
| `points` 模块（账户 / 流水 / 积分商品 / 兑换单） | ✅ | `V16__init_points.sql` 迁移通过，余额与库存约束生效 |
| 平台后台：发布积分商品、上下架、按钱包发放积分、流水与兑换记录 | ✅ | 后台发放后移动端余额实时变化 |
| 移动端：底部 Tab「积分」+ 兑换页 + 我的兑换 | ✅ | 兑换后扣积分、扣库存并生成流水 |
| 并发与边界：超兑、负余额、限兑、下架商品 | ✅ | 单元测试覆盖（`PointsServiceTest`） |
| 账号密码注册/登录（普通注册方式） | ✅ | `identity.credential` + BCrypt + 连续 5 次失败锁定 15 分钟；钱包登录保持不变 |
| 登录 UI：移动端登录/注册页、平台/商户后台双登录 Tab | ✅ | 两种方式任选其一，会话与权限模型一致 |
| 积分消费支付密码 | ✅ | 6 位数字 + BCrypt + 连续 5 次锁定；未设置/错误/锁定分别返回 409/401/423 |
| 个人中心支付密码管理 | ✅ | 未设置可设置、已设置可改密；兑换弹层强制输入 |
| 积分多份兑换 | ✅ | 1–99 份/次，按份扣积分与库存，每人限兑按累计份数（含历史）校验 |
| 积分商品编辑与逻辑删除 | ✅ | 编辑校验库存≥已兑；删除写 `deleted_at`，前后台均不可见、不可兑换，行数据保留 |
| 积分商品封面上传 | ✅ | 复用 MinIO 上传（≤2MB），`cover_url` 保存 URL；历史 base64 封面兼容 |
| 用户端团队明细 | ✅ | 按邀请关系递归统计多级下级，分页展示其兑换记录与团队人数 |
| 后台按团队查询/导出 | ✅ | teamOf 过滤该团队全部多级下级的兑换记录，支持与关键词/商品/状态/时间组合，导出同条件 |
| 兑换记录查询与导出 | ✅ | 展示兑换单号与钱包/账号/昵称；按关键词/商品/状态/时间分页筛选；CSV 导出复用筛选条件 |
| CSV 导出中文兼容 | ✅ | 中文列名/文件名，UTF-8 BOM + CRLF，Excel 打开无乱码 |
| 后台账号管理 / 强制改密 | ✅ | 系统设置可建号、重置密码、强制改密；登录响应带标记，改密后才可进入控制台 |
| 前端账号管理 | ✅ | 系统设置分页查询移动端账号，冻结后登录 403，可重置密码/强制改密 |
| 邀请码与上下级绑定 | ✅ | 每个用户唯一邀请码（V19）；注册/首次钱包登录可填邀请码，无效码 422；邀请页可复制链接 |
