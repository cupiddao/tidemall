---
name: usdt-payment-flow
description: "端到端实现或修改 USDT(BSC/BEP-20) 支付链路：创建支付意图、前端 approve+payOrder、链上事件监听与确认数、订单状态推进、退款与对账。Use when 接入支付、排查支付确认/金额不一致/重复入账、新增链上事件或修改合约调用时。"
argument-hint: "场景，例如：排查订单已付款但仍显示待支付"
---
# USDT 支付链路

## 何时使用

- 新增/修改支付相关接口、状态机或合约调用。
- 排查「已付款未到账」「金额不对」「重复入账」「确认数不动」。
- 切换合约版本或链（56 ↔ 97）。

## 事实源

| 内容 | 位置 |
| --- | --- |
| 流程与合约接口 | [docs/04-auth-and-payment.md](../../../docs/04-auth-and-payment.md) |
| 状态机 | [docs/03-data-model.md](../../../docs/03-data-model.md) |
| 合约 | `contracts/src/MallPaymentRouter.sol` |
| 索引器 | `platform/apps/mall-chain-indexer` |

## 金额换算（最容易错）

```
业务金额: amount_minor（6 位小数）
链上金额: chain_amount = amount_minor * 10^(tokenDecimals - 6)
BSC USDT tokenDecimals = 18  →  chain_amount = amount_minor * 10^12
```

- 只允许通过 `Money.toChainAmount(tokenDecimals)` 换算；禁止散落 `1e18`。
- 反向换算必须整除，否则视为配置错误并告警。
- 合约内手续费：`fee = amount * feeBps / 10_000`（向下取整），链下必须同算法核对。

## 标准实现步骤

1. **契约**：确认 `PaymentIntent` 字段（orderKey、amountMinor、chainAmount、feeBps、merchant、token、chainId、deadline）。
2. **后端**：`POST /orders` 在**同一事务**内创建订单 + 预留库存 + 支付意图。
3. **前端**：`allowance` 不足先 `approve`；再 `payOrder`；两笔交易都要处理拒绝与失败。
4. **索引器**：
   - `toBlock = latest - confirmations`，避免确认数抖动；
   - 事件唯一键 `(chain_id, tx_hash, log_index)`；
   - 处理顺序：写 `chain_event` → 幂等应用 → 发布领域事件；
   - 重组：`block_hash` 变化 → 回滚该高度之后事件 → 从安全块重放。
5. **订单**：`markPaid` 用条件更新；金额不匹配进 `UNDERPAID/OVERPAID`，绝不自动发货。
6. **对账**：按天拉链上日志与本地记录比对，差异只报告不自动改账。

## 幂等与并发

| 操作 | 幂等键 |
| --- | --- |
| 下单 | `(buyer_id, idempotency_key)` |
| 支付确认 | `payment_intent.order_key` + 状态 CAS |
| 事件消费 | `(chain_id, tx_hash, log_index)` |
| 结算入账 | `(order_id, entry_type)` |
| 打款 | `(merchant_id, period)` |

## 排查手册

| 现象 | 先查 |
| --- | --- |
| 已付款仍待支付 | `payment.chain_event` 是否有该 tx？`block_number <= latest-3`？`order_key` 与合约事件一致？RPC 是否落后？ |
| 金额差 10^12 | `tokenDecimals` 读取错误 / 硬编码 18 |
| 重复入账 | 事件唯一键缺失或 `apply` 未做 CAS |
| 确认数不涨 | 索引器游标卡住 / `toBlock` 计算为负 / RPC 限流 |
| 退款失败 | 是否已 `released`；`REFUND_ROLE` 是否有权限；合约余额是否足够 |

## 验证

```bash
forge test --root contracts -vvv
mvn -f platform/pom.xml -pl apps/mall-chain-indexer -am test
# 本地链：anvil + 部署 MockUSDT/Router + 跑一笔支付
anvil --fork-url $BSC_RPC --chain-id 56
```
