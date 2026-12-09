> 说明：v2.0 已移除 Web3 钱包登录、USDT 链上支付与结算。本文中钱包/USDT/链上章节为历史设计存档；
> 现行登录仅账号密码，订单支付为积分支付（下单扣积分、售后退积分）。

# 04 · 账号登录与积分支付

## 1. 平台管理员 MFA（v2.0）

平台后台管理员可开启 TOTP 两步验证（Google Authenticator / 1Password 等）：

| 接口 | 说明 |
| --- | --- |
| `GET /api/admin/v1/auth/mfa/status` | 当前管理员 MFA 状态 |
| `POST /api/admin/v1/auth/mfa/setup` | 生成 secret、otpauth URL（后台直接渲染二维码供扫码）与 8 个一次性恢复码 |
| `POST /api/admin/v1/auth/mfa/confirm` | 输入动态码完成绑定，同时吊销所有旧 refresh token |
| `POST /api/admin/v1/auth/mfa/disable` | 输入动态码或恢复码关闭 MFA |
| `POST /api/admin/v1/auth/mfa/verify` | 登录挑战校验：`{mfaToken, code, deviceId}` → 令牌 |

登录流程：密码/钱包登录成功后若 MFA 已开启，只返回 5 分钟有效的 `mfaToken`（不返回 access/refresh token），
校验动态码后才签发令牌；移动端登录平台管理员账号会被拒绝，必须走平台后台完成 MFA。
TOTP 每次使用记录 step 防重放，挑战最多 5 次失败。

## 2. 登录与身份（钱包签名 / 账号密码）

### 1.1 登录消息（类 SIWE，自研精简版）

```
Sign in with your wallet:
{address}

Nonce: {nonce}
Chain ID: {chainId}
Issued At: {iso8601}
Expiration Time: {iso8601}
Domain: {host}
Statement: Sign in to this platform. This request will not trigger a blockchain transaction or cost any gas.
```

- `nonce`：32 字节随机 hex，Redis `SET NX` 存 **5 分钟**，`GETDEL` 消费，一次性。
- `domain` 必须与请求 `Origin` 匹配（防钓鱼重放）；`chainId` 必须属于白名单（56/97）。
- 前端用 `viem` 的 `signMessage`（EIP-191 `personal_sign`）。
- 后端：`Sign.signedPrefixedMessageToKey(message, signature)` 恢复公钥 → 地址；对智能钱包（ERC-4337 / Safe）
  走 `EIP-1271.isValidSignature(hash, signature)` 链上校验（RPC 调用，带 3s 超时 + 结果缓存 60s）。

### 1.2 令牌

| 令牌 | 载体 | TTL | 说明 |
| --- | --- | --- | --- |
| Access | `Authorization: Bearer <JWT>` | 15 min | HS256（后续可换 RS256），claims：`sub(userId)`, `wallet`, `roles`, `merchantId`, `jti` |
| Refresh | HttpOnly Cookie（同域）/ body（App） | 30 d | 随机 256bit，DB 存 SHA-256，**轮换 + 复用检测**（旧 token 再用则全端下线） |

- 刷新时以条件更新原子撤销旧 token（`revoked_at is null` 才更新成功），并发双请求只有一个能拿到新 token；失败方按复用处理并撤销该用户全部 refresh token。
- 浏览器端在 access token 过期前 30 秒主动刷新；收到 401 时只发起一次刷新并重放原请求。
- 刷新失败（refresh token 过期/复用）会清理本地会话并回到登录页，不会把过期 token 当作已登录状态。
- 管理员额外要求：`ADMIN` 角色 + 可选 TOTP 二次验证（`identity.mfa_secret`）。
- 登出：`revoked_at` 置位 + Redis `jwt:blacklist:{jti}`（TTL = 剩余有效期）。

### 1.3 角色模型

`BUYER`（默认）| `MERCHANT_OWNER` | `MERCHANT_STAFF` | `PLATFORM_ADMIN` | `PLATFORM_FINANCE` | `PLATFORM_SUPPORT`
权限以 `user_role(user_id, role, scope_id)` 存储，`scope_id` 为商户 ID（商户侧）或 NULL（平台侧）。
守卫注解：`@RequireRole("PLATFORM_ADMIN")` / `@RequireMerchantScope`（校验路径中的 merchantId 属于当前用户）。

### 1.4 账号密码注册与登录

与钱包签名并列的普通注册方式，适用于没有钱包的买家；两条路径签发同样的 access/refresh 令牌，权限模型不变。

| 项 | 说明 |
| --- | --- |
| 注册 | `POST /api/app/v1/auth/register`：账号 4-64 位（字母或数字开头，可含字母数字 `. _ @ -`），密码 8-64 位，昵称可选；默认角色 `BUYER`，注册成功即登录 |
| 登录 | `POST /api/app/v1/auth/login`（移动端）、`POST /api/admin/v1/auth/login`（平台后台）、`POST /api/merchant/v1/auth/login`（商户后台） |
| 存储 | `identity.credential(user_id, login_name, password_hash, failed_attempts, locked_until, last_login_at)`，`login_name` 统一小写 |
| 哈希 | BCrypt（strength 10），永不存明文；账号不存在时也执行一次等价校验，避免按响应时间枚举已注册账号 |
| 锁定 | 连续 5 次密码错误锁定 15 分钟（`ACCOUNT_LOCKED`，HTTP 423）；登录成功清零 |
| 无钱包账号 | `identity.app_user.primary_wallet` 可空；纯账号用户 JWT 不含 `wallet` claim，前端按昵称展示 |
| 错误码 | `INVALID_CREDENTIALS`(401)、`ACCOUNT_LOCKED`(423)、`LOGIN_NAME_TAKEN`(409)、`VALIDATION_FAILED`(400) |

> 账号密码只用于登录，不持有私钥；USDT 支付、提现与佣金同步仍需连接钱包签名。后台的积分发放既支持钱包地址，也支持账号密码用户的登录名。

### 1.5 支付密码（站内消费二次确认）

积分兑换等站内消费需要 6 位数字支付密码，与登录密码相互独立；钱包用户同样需要设置。

| 项 | 说明 |
| --- | --- |
| 状态 | `GET /api/app/v1/payment-password` → `{set, locked, lockedUntil}` |
| 设置 | `POST /api/app/v1/payment-password`，body `{password}`（6 位数字）；已设置返回 409 `PAYMENT_PASSWORD_ALREADY_SET` |
| 修改 | `PUT /api/app/v1/payment-password`，body `{oldPassword,newPassword}`；原密码错误 422，未设置 409 |
| 校验 | 兑换接口 `POST /api/app/v1/points/products/{id}:redeem` 必须带 `{paymentPassword}`，服务端 BCrypt 校验通过后才扣积分；错误返回 422（用 401 会被前端 token 刷新重试，导致一次输入记两次失败） |
| 存储 | `identity.payment_password(user_id, password_hash, failed_attempts, locked_until)`，BCrypt(10) |
| 锁定 | 连续 5 次错误锁定 15 分钟（423），成功校验清零；校验使用独立事务，兑换失败回滚不会重置错误次数 |
| 前端 | 个人中心「支付密码」页（设置/修改）；兑换弹层输入 6 位密码，未设置时引导去设置 |

### 1.6 邀请码与上下级关系

每个用户拥有唯一邀请码（10 位大写十六进制，由用户 ID 派生），注册时可填写邀请码绑定上级。

| 项 | 说明 |
| --- | --- |
| 邀请码 | `identity.app_user.invite_code`（NOT NULL，唯一索引）；新用户创建时生成，存量用户由 V19 迁移按同一算法回填 |
| 绑定 | **账号密码注册 `POST /api/app/v1/auth/register` 必须填写 `inviteCode`**；钱包首次登录 `POST /api/app/v1/auth/verify` 仍可选。邀请码**只在创建账号时生效**，老用户传了也忽略 |
| 初始邀请码 | 首次部署可设置环境变量 `INITIAL_INVITE_CODE`（4-16 位字母/数字），使用该码注册的用户不绑定上级；首批用户注册完成后建议清空该变量 |
| 关系 | `referrer_id` 指向邀请人，`invited_at` 记录绑定时间；绑定后不可更改 |
| 无效码 | 422 `INVITE_CODE_INVALID`，注册/首次登录直接失败 |
| 查询 | `GET /api/app/v1/referral` → 自己的邀请码、已邀请人数与最近 50 位好友（仅展示昵称/时间，不暴露钱包） |
| 团队 | 团队 = 通过邀请关系递归得到的全部下级（多级），移动端「积分兑换 → 团队明细」查看下级兑换记录 |
| 前端 | 「我的 → 邀请好友」页展示邀请码与邀请链接（`/login?invite=CODE` 自动预填）；登录页的钱包 Tab 与注册 Tab 均有邀请码输入 |

### 1.7 后台账号与强制改密

| 项 | 说明 |
| --- | --- |
| 后台账号管理 | 「系统设置 → 后台账号」列出拥有 `PLATFORM_*` 角色的账号（含钱包登录账号），可新建账号（账号 + 初始密码 + 角色）、重置密码、强制改密 |
| 新建 | `POST /api/admin/v1/system/admins`，角色限 `PLATFORM_ADMIN` / `PLATFORM_FINANCE` / `PLATFORM_SUPPORT`；创建后**首次登录必须改密** |
| 重置密码 | `POST /api/admin/v1/system/admins/{userId}:reset-password`，写入新密码并自动置「需改密」 |
| 强制改密 | `POST /api/admin/v1/system/admins/{userId}:force-password-change`，不重置密码，只要求下次登录修改 |
| 标记存储 | `identity.credential.must_change_password`（V22），登录响应返回 `mustChangePassword` |
| 改密接口 | `PUT /api/app/v1/auth/password`、`PUT /api/admin/v1/auth/password`，body `{oldPassword,newPassword}`；校验原密码，成功后清除标记 |
| 前端拦截 | 后台登录后若 `mustChangePassword=true`，先展示「修改登录密码」强制页，改完才进入控制台；移动端登录后跳转 `/change-password` |

### 1.8 前端账号管理

「系统设置 → 前端账号」管理移动端用户（排除拥有 `PLATFORM_*` 角色的后台账号）。

| 项 | 说明 |
| --- | --- |
| 列表 | `GET /api/admin/v1/system/users?keyword=&status=&page=&size=`，展示账号/钱包、昵称、角色、状态、邀请码、是否需改密、创建时间 |
| 冻结/启用 | `POST /api/admin/v1/system/users/{userId}:status`，body `{status:"ACTIVE"\|"FROZEN"}`；冻结后该账号登录返回 403 `ACCOUNT_DISABLED` |
| 重置密码 | `POST /api/admin/v1/system/users/{userId}:reset-password`，仅账号密码用户可用，重置后强制改密 |
| 强制改密 | `POST /api/admin/v1/system/users/{userId}:force-password-change` |

### 1.9 安全清单

- nonce 一次性 + 绑定 domain/chainId/过期时间；消息中必须含地址，防止跨地址重放。
- 所有写接口校验 `Origin`/`Referer` + CSRF（cookie 模式）+ 限流（登录 10 次/分钟/IP）。
- 日志脱敏：不记录完整签名，只记录 `signature[0:10]...`。
- 地址统一 `toLowerCase()` 存储（EIP-55 仅用于展示）。

## 2. USDT 计价与支付

### 2.1 币种常量

| 网络 | chainId | USDT（BEP-20） |
| --- | --- | --- |
| BSC 主网 | 56 | `0x55d398326f99059fF775485246999027B3197955`（18 位精度！） |
| BSC 测试网 | 97 | 使用 `MockUSDT`（可配置 6/18 位） |

> ⚠️ BSC 上的 USDT 实际是 **18 位小数**，而业务金额按 **6 位** 记账。
> 统一规则：内部一律 `amount_minor`（6 位），与链交互时 `chainAmount = amount_minor * 10^(tokenDecimals-6)`；
> `tokenDecimals` 从合约/配置读取并缓存。合约内用 `IERC20.decimals()` 计算，避免硬编码。
> 若 `tokenDecimals < 6` 则拒绝启动（配置校验）。

### 2.2 合约接口（`MallPaymentRouter`）

```solidity
struct Payment {
    address payer;
    address merchant;
    uint256 amount;        // 含手续费总额（token 最小单位）
    uint256 fee;           // 平台手续费
    uint64  paidAt;
    bool    released;      // 商户份额是否已释放到可提现
    bool    refunded;
}

function payOrder(bytes32 orderKey, address merchant, uint256 amount, uint256 deadline) external;
function setMerchantFeeBps(address merchant, uint16 feeBps) external; // DEFAULT_ADMIN_ROLE
function effectiveFeeBps(address merchant) external view returns (uint16);
function release(bytes32 orderKey) external;                 // 到期或 RELAYER 提前释放
function refund(bytes32 orderKey) external;                  // REFUND_ROLE，仅未释放，全额原路退回
function withdraw() external;                                 // 商户提取可结算余额
function setFeeBps(uint16 bps) external;                      // DEFAULT_ADMIN_ROLE，≤1000
event OrderPaid(bytes32 indexed orderKey, address indexed payer, address indexed merchant, uint256 amount, uint256 fee);
event Released(bytes32 indexed orderKey, address indexed merchant, uint256 amount);
event OrderRefunded(bytes32 indexed orderKey, address indexed payer, uint256 amount);
```

**托管规则**
- 付款时：按商户费率（未配置时回落全局 `feeBps`）计算 `fee`，转入 `treasury` 的金额在 `release` 时结算；`amount - fee` 记入 `pending[merchant]`。
- 平台后台调整商户佣金时会同步 `setMerchantFeeBps`；存在待付款订单或未终态支付意图时拒绝变更，保证支付意图快照与链上费率一致。
- `release(orderKey)`：`block.timestamp >= paidAt + releaseDelay`（默认 7 天）任何人可调；`RELAYER_ROLE` 可提前释放（买家确认收货）。
- `refund(orderKey)`：未释放前可由 `REFUND_ROLE` **全额**退回买家（手续费与商户份额都还在合约内）；部分退款由平台资金池处理，不在合约内做。
- `withdraw()`：商户把已释放余额提到自己的 `payout_address`（合约记录 `merchantBalance`）。
- 更换 `payout_address`：owner 钱包对固定消息（domain/chainId/merchantId/oldAddress/newAddress/issuedAt）签名；后端校验链、5 分钟时间窗，并拒绝存在待付款订单、未终态支付意图或 `REQUESTED`/`SUBMITTED` 提现时变更。
- 防重放：`payments[orderKey].paidAt != 0` 直接 revert；`orderKey` 由服务端 `keccak256(orderNo|salt)` 生成。
- 防误付：`deadline` 过期 revert；`merchant != address(0)`；`amount > 0`；`Pausable` 紧急熔断。

### 2.3 支付编排（后端）

```
1. POST /api/app/v1/orders
   → order(AWAITING_PAYMENT) + inventory.reserve
2. POST /api/app/v1/orders/{orderNo}/payment-intent
   → paymentIntent(INITIATED, expiresAt=paymentDeadline)
   → 返回 { orderNo, orderKey, amountMinor, chainAmount, feeBps, merchantAddress, routerAddress, tokenAddress, chainId, expiresAt }
   （幂等：重复调用返回同一 intent；非 AWAITING_PAYMENT 拒绝）

3. 前端 /pay/:orderNo：USDT.approve(router, chainAmount) → router.payOrder(orderKey, merchant, chainAmount, deadline)
   支付页每 4s 轮询 GET /api/app/v1/orders/{orderNo}/payment，直到 CONFIRMED / 终态

4. chain-indexer（默认每 3s 一轮）：
   a. 取 latest block；cursor 持久化在 payment.indexer_cursor
   b. eth_getLogs(address=router, from=lastScanned+1, to=latest)
   c. 事务写 chain_event（唯一键 chain_id+tx_hash+log_index），标记 confirmations
   d. OrderPaid → payment.apply(event) 幂等；confirmations ≥ 阈值 → CONFIRMED
   e. 每轮刷新近期未确认 intent 的 confirmations；cursor 区块哈希不一致时回滚 reorg-window 并标记 REORGED

5. payment 调用 order.markPaid → 状态 PAID；settlement 记录 SALE/COMMISSION 账本（PENDING）
6. 商户发货 → `SHIPPED`；买家确认收货或 7 天自动完成 → `COMPLETED`
7. settlement：COMPLETED 时 SALE/COMMISSION 由 PENDING → AVAILABLE；worker 每 30s 幂等同步订单与账本
8. 商户 `POST /payouts` 申请全额提现 → 商户钱包调用 `router.withdraw(payoutAddress)` → 上报 txHash →
   indexer 监听 `Withdrawn` 事件回填并确认 payout，账本写入负数 PAYOUT
9. 售后：买家申请 → 商户/平台审批 → 订单 `REFUNDING` + payment `REFUND_PENDING`；
   具备 `REFUND_ROLE` 的钱包调用 `router.refund(orderKey)` → indexer 监听 `OrderRefunded` →
   订单 `REFUNDED`、intent `REFUNDED`、账本 SALE/COMMISSION → REVERSED
```

**链事件幂等与失败重试**
- 已处理的 `(chain_id, tx_hash, log_index)` 直接短路，不重复推进订单或写账本；支付事件在 reorg 回滚后允许重放。
- 退款事件要求 intent 处于 `REFUND_PENDING`、chain/router/payer 与 intent 完全一致，金额必须等于全额；已 `REFUNDED` 的重放为 no-op。
- indexer 遇到事件处理异常时**不推进游标**，记录失败块并从该块重试，避免跳过退款；持续失败需告警并按 runbook 人工处理毒丸事件。

**幂等键**
| 步骤 | 键 |
| --- | --- |
| 下单 | `Idempotency-Key` 头 + `(buyer_id, idempotency_key)` |
| 链事件 | `(chain_id, tx_hash, log_index)` |
| 支付确认 | `payment_intent.order_key` 唯一 + 状态机 CAS |
| 结算 | `(order_id, entry_type)` 唯一 |
| 提现 | payout_no 唯一 + `Withdrawn` 事件回填 |
| 打款 | `(merchant_id, period)` 唯一 |

### 2.4 异常处理

| 情况 | 处理 |
| --- | --- |
| 用户少付 | 标记 `UNDERPAID`，不发货，进入人工/自动退款工单 |
| 用户多付 | 按订单金额入账，差额记 `OVERPAY` 账本，人工退差 |
| 交易 pending 超时 | 前端提示「加速/取消」，订单到期自动关闭；链上后到账则进 `LATE_PAYMENT` 人工处理 |
| 链重组 | `block_hash` 不一致 → 回滚该高度之后事件 → 从 `SAFE_BLOCK` 重放 |
| 合约暂停 | 下单接口返回 `PAYMENT_UNAVAILABLE`，购物车不受影响 |
| RPC 故障 | 多 RPC 轮询（主备），连续失败 > 5 次告警并降级为「延迟确认」 |

### 2.5 对账

- 每日 02:00（worker）：`PaymentApi.reconcile` 只汇总配置链上 **当日 00:00–24:00 UTC 确认**的支付意图与对应订单状态，差异写入 `payment.recon_report`；同一日期重跑为幂等 upsert。
- 手动触发：`POST /api/admin/v1/recon:run?date=YYYY-MM-DD`（默认 T-1）。
- 差异分类（v1）：`diff` 明细含 `orderNo`、`intentStatus`、`orderStatus`、`txHash`；对账只报告不自动修账。

### 2.6 密钥与运维

- 平台/商户私钥**永不入库**：`RELAYER` 使用 KMS/HSM 或独立的签名服务；MVP 用环境变量注入的测试密钥并在启动时检测（mainnet 禁止）。
- 合约管理员使用多签（Safe）地址；`REFUND_ROLE` 授予运营多签。
- 合约地址、USDT 地址、RPC、确认数、释放延迟全部通过配置中心/环境变量注入，启动时做链 ID 与合约 `usdt()` 一致性校验。
