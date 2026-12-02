# TideMall Contracts (Foundry)

`MallPaymentRouter`：BSC 上的 USDT 收款与托管合约。

## 依赖

`lib/` 已内置 `forge-std` 与 `openzeppelin-contracts v5.0.2`，克隆后可直接测试。
若 `lib/` 被清理，重新拉取（需要仓库本身是 git 仓库）：

```bash
forge install foundry-rs/forge-std --no-commit
forge install OpenZeppelin/openzeppelin-contracts@v5.0.2 --no-commit
```

## 测试 / 格式化

```bash
forge fmt
forge test -vvv
forge test --match-test testFuzz -vvv
```

## 部署

```bash
cp .env.example .env && set -a && . ./.env && set +a
forge script script/Deploy.s.sol --rpc-url "$BSC_TESTNET_RPC" --broadcast
```

部署后把地址写入 `infra/.env`（`PAYMENT_ROUTER_ADDRESS`）与 `web/packages/shared/src/chain/addresses.ts`，
并同步 `docs/04-auth-and-payment.md`。

## 关键不变量

1. `orderKey` 只能支付一次；`deadline` 过期拒绝。
2. 手续费与商户份额在 `release` 前都留在合约内，因此退款可全额原路退回。
3. `release` 后不可退款（转为平台资金池人工处理）。
4. 费率上限 1000 bps；释放延迟上限 30 天；管理员应为多签。
5. USDT 使用 `SafeERC20`，不假设 18 位精度（合约按最小单位处理）。
