> 说明：v2.0 已移除 `/api/merchant/**`、支付/结算接口与钱包签名登录；订单入口为
> `POST /api/app/v1/orders/points`（积分支付），下文历史接口以档案形式保留。

# 08 · API 约定

## 1. 基本规则

- 三个 BFF 前缀固定：`/api/app/v1`、`/api/admin/v1`、`/api/merchant/v1`；版本号在路径中，破坏性变更升 `v2`。
- 资源用复数名词；动作用子资源或 `:action`：`POST /orders/{no}:cancel`、`POST /aftersales/{no}:approve`。
- 时间：ISO-8601 UTC（`2026-11-03T08:30:19Z`）；金额：`*Minor`（字符串传输，避免 JS 精度丢失）。
- 所有请求带 `X-Request-Id`（缺省由网关生成），响应头回传 `X-Trace-Id`。

## 2. 响应包络

```json
{ "code": "OK", "message": null, "data": { }, "traceId": "6f1c..." }
```

错误（HTTP 状态码语义 + 业务码）：

```json
{ "code": "ORDER_NOT_PAYABLE", "message": "订单当前状态不可支付", "details": {"status":"PAID"}, "traceId": "6f1c..." }
```

| 业务码族 | 含义 |
| --- | --- |
| `AUTH_*` | 未登录/令牌过期/签名无效 |
| `FORBIDDEN_*` | 越权（含商户作用域不匹配） |
| `VALIDATION_*` | 参数错误（附字段级 details） |
| `ORDER_*` `PAYMENT_*` | 交易域错误 |
| `CHAIN_*` | 链交互/确认错误 |
| `RATE_LIMITED` | 限流 |

## 3. 分页与排序

```
GET /api/app/v1/products?page=1&size=20&sort=-createdAt&categoryId=...
→ { "items": [...], "page": 1, "size": 20, "total": 137, "hasNext": true }
```

- `size` 上限 100；深分页禁止（`page * size > 10000` 时要求使用游标 `cursor`）。
- 时间区间查询（如 `createdFrom/createdTo`、`from/to`）跨度不得超过 90 天，越界返回 `VALIDATION_FAILED`（400）。
- 排序字段白名单校验，禁止 SQL 拼接。

## 4. 幂等

- 写接口接受 `Idempotency-Key`（UUID v4），24h 内同 key 返回首次结果（存 Redis + DB 唯一索引）。
- 链上事件、支付确认、结算生成由服务端幂等键保证，不依赖客户端。

## 5. 鉴权

```
Authorization: Bearer <accessToken>
X-Chain-Id: 56
```

| 端 | 登录方式 | 附加校验 |
| --- | --- | --- |
| app | 钱包签名 | `@RequireRole("BUYER")` |
| admin | 钱包签名（+TOTP） | `@RequireRole("PLATFORM_*")` + IP 白名单（生产） |
| merchant | 钱包签名 | `@RequireMerchantScope`（路径 / 头 `X-Merchant-Id` 必须属于当前用户） |

商户端写接口统一携带 `X-Merchant-Id`，BFF 会校验当前 JWT 用户是否为该商户的 `ACTIVE` 成员（`merchant.merchant_staff`）；
公共商品浏览（`GET /api/app/v1/categories*`、`GET /api/app/v1/products*`、`GET /api/app/v1/points/products`）无需登录；
账号密码注册/登录（`/api/*/v1/auth/**`）同样匿名可用。

## 6. 限流

| 路由 | 限制 |
| --- | --- |
| `/auth/nonce` | 10/min/IP + 5/min/address |
| `/auth/verify` | 20/min/IP |
| 下单 / 支付意图 | 5/min/user |
| 查询类 | 120/min/user |
| 上传 | 20/min/user |

## 7. OpenAPI 与前端类型

- 后端使用 springdoc，按 BFF 输出：`/v3/api-docs` → `openapi/{app}.json`（CI 构建产物）。
- 前端 `pnpm gen:api` 生成 `web/packages/shared/src/generated/**`，**禁止手改**。
- 契约测试：`qa-engineer` 维护 `openapi/*.json` 快照，接口变更导致 diff 时 CI 失败并要求显式更新。

## 8. 关键接口清单（MVP）

| 方法 | 路径 | 说明 |
| --- | --- | --- |
| POST | `/api/app/v1/auth/nonce` | 获取签名消息 |
| POST | `/api/app/v1/auth/verify` | 校验签名，签发令牌（首次登录创建账号时可选 `inviteCode`） |
| POST | `/api/app/v1/auth/refresh` | 轮换 refresh |
| POST | `/api/app/v1/auth/register` | 账号密码注册（默认 BUYER，成功即登录；可选 `inviteCode` 绑定上级） |
| POST | `/api/app/v1/auth/login` | 账号密码登录 |
| GET | `/api/app/v1/home` | 首页聚合（Banner/楼层/秒杀/优惠券/推荐，匿名可用） |
| GET | `/api/app/v1/coupons` | 可领取优惠券 |
| GET | `/api/app/v1/coupons/mine?status=UNUSED` | 我的优惠券 |
| POST | `/api/app/v1/coupons/{id}:claim` | 领取优惠券 |
| POST | `/api/app/v1/coupons/apply` | 校验并试算优惠券 |
| GET | `/api/app/v1/points/products` | 积分商品列表（匿名可用） |
| GET | `/api/app/v1/points/account` | 我的积分余额与累计获得/消耗 |
| POST | `/api/app/v1/points/products/{productId}:redeem` | 兑换积分商品（body `{quantity:1-99, paymentPassword}`；扣积分/扣库存/写流水） |
| GET | `/api/app/v1/points/redemptions` | 我的兑换记录 |
| GET | `/api/app/v1/points/team/redemptions?page=&size=` | 团队（多级下级）成员的兑换记录 |
| GET | `/api/app/v1/referral` | 我的邀请码、已邀请人数与好友列表 |
| GET | `/api/app/v1/payment-password` | 支付密码状态（是否已设置/是否锁定） |
| POST | `/api/app/v1/payment-password` | 设置支付密码（6 位数字） |
| PUT | `/api/app/v1/payment-password` | 修改支付密码（校验原密码） |
| GET | `/api/app/v1/categories` | 类目树（仅上架/启用） |
| GET | `/api/app/v1/products?keyword=&categoryId=&includeDescendants=&page=&size=` | 搜索/列表（`includeDescendants` 默认 true，按类目子树聚合） |
| GET | `/api/app/v1/products/{spuId}` | 详情（含 SKU 与可售库存） |
| GET/POST | `/api/app/v1/cart` | 购物车查询 / 加入商品 |
| PUT/DELETE | `/api/app/v1/cart/items/{itemId}` | 修改数量（0 为删除）/ 删除 |
| PUT | `/api/app/v1/cart/items/{itemId}/selected` | 勾选/取消勾选 |
| POST | `/api/app/v1/checkout/quote` | 结算试算（服务端价格 + 抽佣快照） |
| POST | `/api/app/v1/orders` | 下单（`Idempotency-Key` 必填，预留库存） |
| POST | `/api/app/v1/orders/{no}/payment-intent` | 创建/复用 USDT 支付意图 |
| GET | `/api/app/v1/orders/{no}/payment` | 查询支付意图与链上确认数 |
| GET | `/api/app/v1/orders` | 我的订单列表 |
| GET | `/api/app/v1/orders/{no}` | 订单详情（含链上状态） |
| POST | `/api/app/v1/orders/{no}:cancel` | 取消待付款订单并释放库存 |
| POST | `/api/app/v1/orders/{no}:confirm` | 确认收货 |
| GET | `/api/app/v1/orders/{no}/shipment` | 物流信息 |
| POST | `/api/app/v1/aftersales` | 售后申请 |
| GET | `/api/app/v1/aftersales/orders/{no}` | 订单售后状态 |
| GET | `/api/app/v1/merchant-application` | 当前用户商户入驻申请（接口保留；移动端入口已移除） |
| POST | `/api/app/v1/merchant-application` | 提交/重新提交商户入驻申请（接口保留；移动端入口已移除） |
| POST | `/api/admin/v1/auth/login` | 平台后台账号密码登录 |
| PUT | `/api/admin/v1/auth/password` | 修改当前账号登录密码（校验原密码） |
| PUT | `/api/app/v1/auth/password` | 移动端修改登录密码 |
| GET | `/api/admin/v1/system/admins` | 后台账号列表（PLATFORM_* 角色） |
| POST | `/api/admin/v1/system/admins` | 新建后台账号（首次登录强制改密） |
| POST | `/api/admin/v1/system/admins/{userId}:reset-password` | 重置后台账号密码并强制改密 |
| POST | `/api/admin/v1/system/admins/{userId}:force-password-change` | 标记该账号下次登录必须改密 |
| GET | `/api/admin/v1/system/users?keyword=&status=&page=&size=` | 前端账号分页查询（排除平台后台角色） |
| POST | `/api/admin/v1/system/users/{userId}:status` | 冻结 / 启用前端账号 |
| POST | `/api/admin/v1/system/users/{userId}:reset-password` | 重置前端账号密码（强制改密） |
| POST | `/api/admin/v1/system/users/{userId}:force-password-change` | 强制前端账号下次登录改密 |
| GET | `/api/admin/v1/merchants` | 商户审核列表 |
| POST | `/api/admin/v1/merchants/{id}:approve` | 审核通过 |
| POST | `/api/admin/v1/merchants/{id}:reject` | 审核驳回 |
| POST | `/api/admin/v1/merchants/{id}:suspend` | 暂停商户 |
| POST | `/api/admin/v1/merchants/{id}:resume` | 恢复商户 |
| GET | `/api/admin/v1/merchants/{id}/commission` | 商户佣金配置与链上同步状态 |
| PUT | `/api/admin/v1/merchants/{id}/commission` | 设置商户佣金（0–1000 bps，同步合约费率） |
| GET/POST | `/api/admin/v1/categories` | 类目树 / 新建类目 |
| PUT | `/api/admin/v1/categories/{id}` | 更新类目（名称/图标/排序/启停） |
| DELETE | `/api/admin/v1/categories/{id}` | 删除叶子类目（有子类目或商品引用时拒绝） |
| GET | `/api/admin/v1/attributes?keyword=&categoryId=&status=&page=&size=` | 属性模板分页检索 |
| POST | `/api/admin/v1/attributes` | 新建属性模板 |
| PUT | `/api/admin/v1/attributes/{id}` | 编辑属性模板（含所属类目） |
| GET | `/api/admin/v1/products?keyword=&merchantId=&categoryId=&status=&includeDescendants=&page=&size=` | 商品审核分页检索（类目默认含子树） |
| POST | `/api/admin/v1/products/{id}:approve` | 商品审核通过（上架） |
| POST | `/api/admin/v1/products/{id}:reject` | 商品审核驳回 |
| GET | `/api/admin/v1/points/products` | 积分商品列表（含已下架） |
| POST | `/api/admin/v1/points/products` | 发布积分商品（封面先调 `/points/media` 上传拿 URL 再写入 `coverUrl`） |
| POST | `/api/admin/v1/points/products/{id}:status` | 积分商品上架/下架 |
| PUT | `/api/admin/v1/points/products/{id}` | 编辑积分商品（库存≥已兑；传新的 `coverUrl` 替换封面） |
| DELETE | `/api/admin/v1/points/products/{id}` | 逻辑删除积分商品（保留数据库记录） |
| GET | `/api/admin/v1/points/users/{wallet}` | 按钱包查询积分账户 |
| POST | `/api/admin/v1/points/grants` | 发放积分（按钱包或账号登录名，写 GRANT 流水） |
| GET | `/api/admin/v1/points/grants?keyword=&createdFrom=&createdTo=&page=&size=` | 发放记录分页（keyword 匹配钱包/账号/昵称） |
| GET | `/api/admin/v1/points/grants/export?keyword=&createdFrom=&createdTo=` | 按条件导出积分发放记录 CSV（中文表头 + BOM/CRLF） |
| GET | `/api/admin/v1/points/yield-settings` | 积分产出月化率设置 |
| PUT | `/api/admin/v1/points/yield-settings` | 更新积分产出月化率（bps） |
| GET | `/api/app/v1/points/yields` | 我的积分产出概览（仓位 + 产出明细） |
| GET | `/api/app/v1/points/rate` | 积分兑换比例（1 USDT = N 积分，匿名） |
| POST | `/api/app/v1/points/catalog:redeem` | 商城商品积分兑换（扣积分、生成记录，不走订单） |
| GET | `/api/app/v1/points/catalog-redemptions` | 我的商城商品积分兑换记录 |
| POST | `/api/admin/v1/points/media` | 上传积分商品封面（multipart，≤2MB，返回 `{key,url}`） |
| GET | `/api/admin/v1/points/ledger?userId=` | 积分流水（最近 50 条） |
| GET | `/api/admin/v1/points/redemptions?keyword=&teamOf=&productId=&status=&createdFrom=&createdTo=&page=&size=` | 兑换记录分页查询（keyword 匹配钱包/账号/昵称；teamOf 按团队过滤） |
| GET | `/api/admin/v1/points/team-summary?identifier=` | 团队概要（上级身份 + 团队人数） |
| GET | `/api/admin/v1/points/redemptions/export?keyword=&teamOf=&productId=&status=&createdFrom=&createdTo=` | 按条件（含团队）导出兑换记录 CSV |
| POST | `/api/admin/v1/recon:run?date=YYYY-MM-DD` | 触发当日/指定日对账（默认 T-1）；按 UTC 日窗口统计，可幂等重跑 |
| GET | `/api/admin/v1/orders?status=&orderNo=&merchantId=&buyerId=&walletAddress=&createdFrom=&createdTo=&page=&size=` | 平台订单全局查询（只读，`walletAddress` 按买家主钱包过滤） |
| GET | `/api/admin/v1/orders/{no}` | 订单详情：`{order, payment, shipment, timeline}` |
| GET | `/api/admin/v1/orders/{no}/history` | 订单状态时间线 |
| GET | `/api/admin/v1/orders/{no}/payment` | 订单支付意图（平台管理员视图） |
| GET | `/api/admin/v1/finance/recon/reports?from=&to=&page=&size=` | 对账报告分页（区间 ≤ 90 天） |
| GET | `/api/admin/v1/finance/recon/reports/export?from=&to=` | 导出对账报告 CSV |
| GET | `/api/admin/v1/finance/payments?status=&orderNo=&createdFrom=&createdTo=&page=&size=` | 支付意图分页（按创建时间过滤） |
| GET | `/api/admin/v1/finance/payments/export?status=&orderNo=&createdFrom=&createdTo=` | 导出支付流水 CSV |
| GET | `/api/admin/v1/finance/ledger?merchantId=&orderId=&entryType=&status=&createdFrom=&createdTo=&page=&size=` | 结算账本分页（只追加，按创建时间过滤） |
| GET | `/api/admin/v1/finance/ledger/export?merchantId=&orderId=&entryType=&status=&createdFrom=&createdTo=` | 导出结算账本 CSV |
| GET | `/api/admin/v1/finance/payouts?merchantId=&status=&createdFrom=&createdTo=&page=&size=` | 提现批次分页（按创建时间过滤） |
| GET | `/api/admin/v1/finance/payouts/export?merchantId=&status=&createdFrom=&createdTo=` | 导出提现批次 CSV（单次最多 10000 行） |
| POST | `/api/admin/v1/finance/payouts/{no}:cancel` | 取消提现（仅 `REQUESTED`/`SUBMITTED`，幂等，释放 reserved） |
| GET/POST | `/api/admin/v1/marketing/banners` | Banner 列表 / 新建 |
| GET/POST | `/api/admin/v1/marketing/floors` | 首页楼层列表 / 新建 |
| GET/POST | `/api/admin/v1/marketing/flash-sales` | 秒杀场次列表 / 新建 |
| GET/POST | `/api/admin/v1/marketing/coupons` | 优惠券列表 / 新建 |
| GET | `/api/admin/v1/aftersales?status=REQUESTED&page=&size=` | 平台售后分页（旧 `limit` 参数兼容） |
| POST | `/api/admin/v1/aftersales/{no}:approve` | 平台同意售后并生成退款指令 |
| POST | `/api/admin/v1/aftersales/{no}:reject` | 平台拒绝售后 |
| POST | `/api/merchant/v1/merchants` | 商户入驻申请（可对驳回件重新提交） |
| GET | `/api/merchant/v1/merchants/mine` | 当前用户商户 |
| PUT | `/api/merchant/v1/merchants/mine/payout-address` | 更换收款地址（owner 钱包 EIP-191 签名，5 分钟内有效） |
| GET | `/api/merchant/v1/merchants/mine/payout-address-changes?page=&size=` | 收款地址变更历史 |
| GET/POST | `/api/merchant/v1/products` | 商户商品列表 / 新建 |
| PUT | `/api/merchant/v1/products/{id}` | 编辑商品（DRAFT/REJECTED/OFF_SALE） |
| POST | `/api/merchant/v1/products/{id}:submit` | 提交审核 |
| POST | `/api/merchant/v1/products/{id}:off-sale` | 下架 |
| GET/PUT | `/api/merchant/v1/skus/{skuId}/stock` | 查询 / 设置可售库存 |
| GET | `/api/merchant/v1/orders?status=&orderNo=&page=&size=` | 商户订单分页；`orderNo` 服务端大小写不敏感包含匹配 |
| GET | `/api/merchant/v1/orders/{no}` | 商户订单详情 |
| GET | `/api/merchant/v1/orders/{no}/shipment` | 物流信息；未发货返回 `data: null`，非本商户 404 |
| POST | `/api/merchant/v1/orders/{no}:ship` | 发货（carrier/trackingNo） |
| GET | `/api/merchant/v1/aftersales?status=REQUESTED` | 商户售后列表 |
| POST | `/api/merchant/v1/aftersales/{no}:approve` | 同意售后，返回链上退款指令 |
| POST | `/api/merchant/v1/aftersales/{no}:reject` | 拒绝售后 |
| GET | `/api/merchant/v1/settlements` | 账本余额与可提现金额 |
| GET | `/api/merchant/v1/settlements/entries` | 结算账本明细 |
| GET | `/api/merchant/v1/payouts` | 提现批次 |
| POST | `/api/merchant/v1/payouts` | 发起全额提现 |
| POST | `/api/merchant/v1/payouts/{no}:submitted` | 回填提现 txHash |
