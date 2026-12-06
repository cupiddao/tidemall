# 10 · 发布检查单与当前状态

## Release Gate

| 检查项 | 命令 | 状态 |
| --- | --- | --- |
| 后端回归 | `mvn -f platform/pom.xml verify` | ✅ 281 tests（含 points 37 条、账号密码 10 条、支付密码 9 条、邀请关系 6 条、后台账号 5 条、前端账号 5 条；4 个 Testcontainers 用例本机无 Docker 时跳过，CI 执行） |
| 前端回归 | `pnpm --dir web lint && pnpm --dir web test && pnpm --dir web build` | ✅ |
| 端到端回归 | `pnpm --dir web test:e2e` | ✅ 19 个 Playwright 用例（移动端首页/加购/个人中心、平台后台检索/审核/订单钱包查询/仲裁/财务导出、商户订单工作台/订单号服务端搜索/物流查询/收款地址轮换、入驻申请/驳回重提、类目/属性编辑、商户佣金、三端登录自动续期） |
| 本地链闭环 | `./scripts/e2e-anvil.sh` | ✅ Anvil 真实合约支付，意图 CONFIRMED、订单 PAID |
| 合约测试 | `forge test --root contracts` | ✅ 16 passed（Foundry 1.9.0） |
| Flyway 兼容 | 启动时 `flyway validate` | ✅ V1–V22 |
| OpenAPI 同步 | `./scripts/export-openapi.sh` + `pnpm --dir web gen:api` | ✅ 快照已提交，CI 校验无 diff |
| 对账差异 | `POST /api/admin/v1/recon:run` | ✅ 本地 0 差异 |
| 安全审计 | Security Auditor | ✅ 6 项发现已全部修复（0 CRITICAL / 0 HIGH） |
| 回滚演练 | `scripts/rollback.sh` + runbook | ✅ 流程与开关已就绪（需预发实测计时） |
| Docker 部署 | `docker compose build && docker compose up -d` | ⏳ Dockerfile / compose 就绪，本机无 Docker 未实机验证 |
| 查询压测 | `k6 run scripts/load/k6-smoke.js` | ✅ 987 req/s、p95 1.59ms、失败 0（本地） |
| 下单压测 / 灰度 | 预发 300 TPS + 5%→50%→100% | ⏳ 需预发环境与流量入口 |
| Lighthouse | 移动端构建产物 + 4G 模拟 | ✅ Perf 98 / LCP 2.3s / CLS 0（本地 preview） |

## 安全修复记录

| 级别 | 问题 | 修复 |
| --- | --- | --- |
| HIGH | 支付事件未校验商户、chainId、手续费 | `PaymentService.applyOrderPaid` 校验事件 payload 与支付意图一致 |
| HIGH | JWT 默认密钥可预测 | 移除所有默认值，`JWT_SECRET` 必填（至少 32 字节） |
| MEDIUM | Refresh token 复用检测被事务回滚 | `@Transactional(noRollbackFor = BizException.class)` 确保撤销提交 |
| MEDIUM | 优惠券并发重复核销 | `CouponClaimRepository.markUsed` 条件原子更新 |
| MEDIUM | 类目券未限制适用范围 | 下单时按 `CatalogApi.categoryId` 校验 SPU 归属 |
| MEDIUM | 秒杀库存只展示不扣减 | `reserveFlash`/`releaseFlash` 原子预占，取消/超时/退款释放 |
| HIGH | 退款事件未校验 chain/router/payer/状态，索引器失败可跳过 | `applyOrderRefunded` 全量校验 + 事件去重；indexer 不越过失败块，下一轮重试 |
| MEDIUM | Refresh token 并发轮换双请求可能同时成功 | JPQL 条件更新 `revoked_at is null` 原子撤销，仅一个请求签发新 token |
| MEDIUM | ACTIVE 商户无法安全更换收款地址 | owner EIP-191 签名 + 时间窗/链校验 + 提现/未终态支付前置检查 + 审计表 |
| LOW | 商户订单号只过滤当前页、物流仅本次会话可见 | 服务端 `orderNo` 模糊查询 + `GET /orders/{no}/shipment` |

## 已知外部依赖

- BSC 测试网部署与 50 笔真实支付：需要测试网资金、部署私钥与 RPC。
- 图片 CDN：需要对象存储域名与回源配置；代码已支持 `VITE_CDN_BASE_URL`。
- 对象存储：`STORAGE_ENABLED=true` + S3 兼容服务（compose 内为 pgsty/silo，MinIO fork）；本地默认关闭，商品可继续使用 URL。
- 预发下单 300 TPS、限流/熔断与灰度演练：需要预发集群与流量入口。
- 本地 Testcontainers：需要 Docker；无 Docker 时用例自动跳过，CI 会执行。
