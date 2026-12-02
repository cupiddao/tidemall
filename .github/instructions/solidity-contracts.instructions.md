---
description: "Use when writing or reviewing Solidity contracts in contracts/ (USDT payment router, access control, escrow, refunds, Foundry tests)."
applyTo: "contracts/**/*.sol"
---
# Solidity 规范

- 版本固定 `pragma solidity 0.8.24;`；OpenZeppelin Contracts 5.x。
- 所有外部调用使用 `SafeERC20`；金额单位以代币 `decimals()` 为准，不假设 18。
- 遵循 Checks-Effects-Interactions；所有外部入口 `nonReentrant`；资金入口 `whenNotPaused`。
- 使用自定义 error（`error AlreadyPaid(bytes32 orderKey);`）而非长字符串 require。
- 权限：`AccessControl` 角色化（`REFUND_ROLE`、`RELAYER_ROLE`、`DEFAULT_ADMIN_ROLE`），管理员应为多签。
- 事件覆盖所有资金变动，索引字段 ≤ 3 个；事件是链下对账的唯一依据。
- 禁止 `selfdestruct`、`delegatecall`、可升级代理（MVP）；如需升级，先出 ADR。
- 每个分支必须有测试：正常、重复支付、过期、暂停、越权、退款后提现、边界金额（1 wei / 最大值）。
- 使用 `forge fmt` 与 `forge test -vvv`；主网部署前必须 fork 测试 + 第三方审计。
