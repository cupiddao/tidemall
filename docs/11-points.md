# 11 · 积分域（v2.0）

积分是独立领域模块 `mall-points`（schema `points`），与 USDT 主交易链路解耦：
**后台发放积分 → 用户在前端「积分兑换」Tab 兑换积分商品**，不涉及链上资产与结算。

## 1. 数据模型

| 表 | 说明 |
| --- | --- |
| `points.account` | 每用户一行，`balance` 可用余额，`earned_total` / `spent_total` 累计值与累计消耗 |
| `points.ledger` | 变动流水，`delta` 带符号（发放 +，兑换 -），`balance_after` 记录变动后余额，`ref_id` 关联兑换单 |
| `points.product` | 积分商品：所需积分、库存、已兑数量、每人限兑、上下架状态 |
| `points.redemption` | 兑换记录，`product_title` 为兑换时快照 |

约束：余额不可为负（DB CHECK + 领域方法）、`stock >= exchanged`、`per_user_limit > 0`。
并发控制：兑换时对商品行与账户行加 `PESSIMISTIC_WRITE`，避免超兑与负余额。

## 2. 接口

### 移动端（`/api/app/v1/points`）

| 方法 | 路径 | 鉴权 | 说明 |
| --- | --- | --- | --- |
| GET | `/products` | 公开 | 上架中的积分商品列表（按 `sort` 升序） |
| GET | `/account` | 登录 | 当前用户余额、累计获得/消耗 |
| POST | `/products/{productId}:redeem` | 登录 | 兑换数量按**剩余库存 + 后台每人限兑**校验（无前端 99 上限），body `{quantity, paymentPassword}`；校验支付密码后按份扣积分、扣库存并写一条兑换单与流水 |
| GET | `/redemptions` | 登录 | 我的兑换记录 |
| GET | `/team/redemptions?page=&size=` | 登录 | 团队（多级下级）成员的兑换记录，返回团队人数、记录分页与成员身份（钱包/账号/昵称） |

### 平台后台（`/api/admin/v1/points`，`PLATFORM_ADMIN`）

| 方法 | 路径 | 说明 |
| --- | --- | --- |
| GET | `/products` | 全部积分商品（含已下架） |
| POST | `/products` | 发布积分商品（默认上架）；封面先调 `/media` 上传拿 URL，再写入 `coverUrl` |
| POST | `/products/{id}:status` | 上架 / 下架，body `{"status":"ACTIVE"\|"INACTIVE"}` |
| PUT | `/products/{id}` | 编辑商品（名称/副标题/封面/所需积分/库存/每人限兑/排序）；库存不得低于已兑换份数；封面传新的 `coverUrl` 即可替换 |
| DELETE | `/products/{id}` | **逻辑删除**：只写 `deleted_at` 并置为下架，数据库不做物理删除；删除后前台不展示、不可兑换 |
| GET | `/users/{identifier}` | 按**用户ID**或账号密码登录名查询积分账户（不存在返回 404） |
| POST | `/grants` | 给用户发放积分，body `{"identifier","points","remark"}`，其中 `identifier` 填**用户ID或账号密码登录名** |
| GET | `/ledger?userId=` | 最近 50 条积分流水 |
| GET | `/grants?keyword=&createdFrom=&createdTo=&page=&size=` | 发放记录分页（只含 GRANT 流水）；`keyword` 匹配用户ID/账号/昵称，时间范围可按需组合 |
| GET | `/grants/export?keyword=&createdFrom=&createdTo=` | 按相同条件导出积分发放记录 CSV（中文表头、UTF-8 BOM + CRLF） |
| GET | `/redemptions?keyword=&teamOf=&productId=&status=&createdFrom=&createdTo=&page=&size=` | 兑换记录分页查询；`keyword` 匹配用户ID/账号/昵称，`teamOf` 按团队（该用户全部多级下级）过滤，`size` ≤ 100 |
| GET | `/team-summary?identifier=` | 团队概要：上级昵称/钱包/账号与团队人数 |
| GET | `/team-members?identifier=&page=&size=` | 按用户ID/账号查询该用户所有多级下级团队成员（分页） |
| POST | `/media` | 上传积分商品封面（multipart `file`，≤2MB），复用 MinIO，返回 `{key,url}` |
| GET | `/redemptions/export?keyword=&teamOf=&productId=&status=&createdFrom=&createdTo=` | 按相同条件（含团队）导出 CSV：中文表头、UTF-8 BOM + CRLF，状态与时间已本地化 |
| GET | `/yields?keyword=&createdFrom=&createdTo=&page=&size=` | 平台产出记录分页查询；`keyword` 匹配用户ID/账号/昵称；每条记录含关联兑换订单号 |
| GET | `/yields/export?keyword=&createdFrom=&createdTo=` | 导出积分产出记录 CSV（订单号/用户ID/用户UUID/钱包/账号/商品/产出积分/备注/时间） |

错误码：`POINTS_PRODUCT_NOT_FOUND`、`POINTS_PRODUCT_INACTIVE`、`POINTS_PRODUCT_SOLD_OUT`、
`POINTS_INSUFFICIENT`、`POINTS_LIMIT_REACHED`、`POINTS_USER_NOT_FOUND`、`POINTS_STATUS_INVALID`。

## 3. 业务规则

1. **只有存在 identity 档案的用户才能被发放积分**：用户需先用钱包签名或账号密码登录/注册一次（后台查询返回 404 即提示）。
2. 兑换支持一次多份，数量上限 = `min(剩余库存, per_user_limit - 已兑份数)`，按 `单价 × 份数` 扣积分；超出限兑返回 `POINTS_LIMIT_REACHED`，超出库存返回 `POINTS_PRODUCT_SOLD_OUT`。前端不再限制 99 份。
3. 下架商品不出现在移动端列表，且不可兑换（`POINTS_PRODUCT_INACTIVE`）。
3.1 兑换前必须验证支付密码：未设置 409 `PAYMENT_PASSWORD_NOT_SET`、错误 422 `INVALID_PAYMENT_PASSWORD`、连续 5 次错误锁定 15 分钟（423）；错误次数在独立事务中累加，兑换失败回滚不会清零。
4. 发放与兑换都会写入流水，后台可按用户追溯 `balance_after` 链路。
5. 积分不支持透支；余额不足直接拒绝，不会产生负数账户。
6. 后台可编辑在售商品；库存只能调高或调低到不低于已兑换份数，价格调整只影响之后的兑换。
6.1 封面上传：后台 `POST /api/admin/v1/points/media`（multipart）复用 catalog 的 MinIO 存储，按 `points/` 目录归档，返回 `{key,url}`；商品只保存 URL 到 `cover_url`。限制：图片类型 PNG/JPEG/WebP/GIF、≤2MB；MinIO 关闭时返回「object storage is not configured」。历史 base64 data URL 仍兼容（≤200KB），编辑时保留，可在后台重新上传替换。
7. 删除为**逻辑删除**：`points.product.deleted_at` 置位、状态置为 `INACTIVE`，行数据保留；后台列表、移动端列表与兑换接口都会过滤已删除商品。
8. 团队明细按邀请关系递归统计**所有层级下级**（不含自己），移动端「积分兑换 → 团队明细」可查看下级成员的兑换记录与团队人数。
9. 后台兑换记录支持按团队查询：填写上级钱包/账号，即可筛选该团队全部多级下级的兑换记录，并同样支持导出。
10. 后台发放记录支持按用户关键词与时间范围筛选，并可按当前条件导出 CSV（发放单号、用户信息、发放积分、发放后余额、备注、时间）。
11. 后台兑换记录展示兑换单号与用户信息（钱包用户显示地址，账号用户显示登录名/昵称），支持按用户关键词、商品、状态、时间范围分页筛选，并可按当前条件导出 CSV。

### 积分产出周期（测试加速）

生产默认每 **10 天** 产出一次，共 18 期（180 天）。周期可通过环境变量覆盖：

```bash
# 本地测试：每 10 分钟产出一次（18 期 = 3 小时）
TIDEMALL_POINTS_YIELD_PERIOD=PT10M
```

仅对**新创建的积分仓位**生效；已有仓位保留创建时的周期。生产不要设置该变量（默认 PT10D）。

### 3.1 商城商品积分下单（记录模式）

现行主流程：商品页「积分下单」→ 确认弹层（数量 + 支付密码）→ `POST /api/app/v1/points/catalog:redeem`
→ 扣积分并生成兑换记录。商品页**不再进入结算/订单流程**（原「积分下单」订单入口已隐藏）。

| 项 | 规则 |
| --- | --- |
| 扣款 | 按商品积分价 × 数量扣积分，需 6 位支付密码 |
| 记录 | 只生成商城兑换记录，可在「我的 → 我的订单 → 积分兑换记录」或「我的 → 积分订单 → 商城商品兑换」查看；记录展示订单号 |
| 数量 | 前端可输入任意正整数，后端只按剩余库存与积分余额校验，无 99/固定上限 |
| 边界 | 不生成订单、不扣库存、不进入发货/售后流程 |
| 订单 API | `POST /api/app/v1/orders/points` 保留，但当前前端商品页不提供入口 |

### 3.1.1 商城商品积分兑换记录

平台所有在售商城商品都支持积分兑换：

| 项 | 规则 |
| --- | --- |
| 积分价 | 平台发布商品时直接填写积分价；商品列表/详情**只展示积分** |
| 兑换 | 校验支付密码 → 扣积分 → 写 `REDEEM` 流水（`refType=CATALOG_REDEMPTION`）→ 生成兑换记录 |
| 边界 | **不生成订单、不扣库存、不进入发货/售后/结算流程**；兑换记录在「我的 → 积分订单 → 商城商品兑换」展示 |
| 匿名 | 兑换需登录 |

接口：

| 方法 | 路径 | 说明 |
| --- | --- | --- |
| POST | `/api/app/v1/points/catalog:redeem` | body `{spuId,skuId,quantity,paymentPassword}`，扣积分并生成记录 |
| GET | `/api/app/v1/points/catalog-redemptions` | 我的商城商品兑换记录 |

### 3.2 积分产出（兑换返积分）

积分专区兑换成功后，会按本次消耗的积分创建「产出仓位」：

| 项 | 规则 |
| --- | --- |
| 本金 | 本次兑换消耗的积分（`points_cost`） |
| 周期 | 从兑换时刻起，每 **10 天**产出一次，共 **18 期（180 天）** |
| 每期产出 | 按**消耗积分本金**计算：`本金 × 月化率 × 10 / 30`，与 USDT 无关，余数顺延到下一期 |
| 月化率 | 后台「积分管理 → 产出设置」配置（`monthlyRateBps`，500 = 5%/月，0–100%） |
| 调整 | 保存后**下一期起**按新月化计算，已产出的积分不变 |
| 入账 | 每次产出写一条 `YIELD` 积分流水，余额 / 累计获得同步增加 |
| 结算 | `mall-worker` 的 `PointsYieldJob` 每 60s 扫描到期仓位，行锁保证幂等 |

接口：

| 方法 | 路径 | 说明 |
| --- | --- | --- |
| GET | `/api/admin/v1/points/yield-settings` | 查看当前月化率 |
| PUT | `/api/admin/v1/points/yield-settings` | 设置月化率，body `{"monthlyRateBps":500}`；产出只按积分本金计算，不再配置 USDT 兑换比例 |
| GET | `/api/app/v1/points/yields` | 我的产出概览：月化、累计本金/产出、仓位列表、产出明细 |

## 4. 前端入口

- 移动端底部 Tab：`首页 / 积分 / 购物车 / 我的`（分类入口已隐藏）；`/points` 页展示余额卡、积分好物网格与「我的兑换」。
- 首页新增「积分好物」横滑区块：直接展示积分商品与积分价，登录后可原地兑换（数量步进 + 支付密码），无需进入积分页。
- 「我的 → 积分订单」（`/points/orders`）展示累计兑换笔数、消耗积分与每笔积分订单（商品、份数、消耗积分、状态、时间）；也可从「我的兑换」右上角或订单页右上角进入。
- 个人中心「支付密码」页（`/payment-password`）用于设置/修改 6 位支付密码；兑换弹层未设置时会引导跳转。
- 平台后台左侧「积分管理」：积分商品（发布/上下架）、积分发放（按钱包/账号查询 + 发放 + 发放记录筛选/导出 + 用户流水）、兑换记录。
- 未登录时移动端仍可浏览积分商品，点击兑换提示先登录。

## 5. 后续可扩展

- 下单/评价返积分（`points.ledger` 增加 `EARN_ORDER` 类型 + 订单事件监听）
- 积分有效期与过期批次
- 兑换实物商品时生成履约单，接入 `mall-fulfillment` 发货流程

### 用户 ID

所有用户拥有对外展示的递增唯一 ID（`identity.app_user.user_no`，从 **20000** 开始，数据库序列分配）：

- 移动端「我的」展示 `用户ID 20010` 形式
- 平台后台「系统设置 → 前端账号」展示用户ID
- 积分发放/兑换记录、CSV 导出包含用户ID
- 积分兑换记录展示业务订单号（`RD` + 12 位十六进制），移动端与后台兑换记录一致

积分产出仓位与 YIELD 流水均通过 `redemptionId` 关联到产生它的兑换订单，展示为 `RD...` 订单号；移动端「积分订单」与后台「产出记录」均展示该订单号。
