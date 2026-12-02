---
description: "Use when writing React/TypeScript code in web/ (components, hooks, data fetching, wallet interaction, styling, accessibility)."
applyTo: "web/**/*.{ts,tsx,css}"
---
# React 前端规范

## 基础

- React 19 + TypeScript strict + Vite；函数组件 + 具名导出；文件 `PascalCase.tsx`（组件）/ `camelCase.ts`（工具）。
- 路由：`react-router` 的 data router；页面级懒加载。
- 数据：TanStack Query；queryKey 统一 `['resource', params]`；写操作 `useMutation` + 失效相关 key。
- 状态：仅全局 UI 状态用 Zustand；服务端数据不要复制进 store。

## 禁止

- 组件内直接 `fetch`/`axios`——必须走 `@tidemall/shared` 的生成客户端。
- 手写合约 ABI 或地址——从 `@tidemall/shared/chain` 导入。
- 内联硬编码颜色/间距——使用 `packages/ui` 的设计令牌或 Tailwind 主题。
- `any`；`@ts-ignore`（需注释原因并开 issue）。

## 钱包交互（wagmi + viem）

```ts
const { writeContractAsync } = useWriteContract();
// 1) 校验 chainId 2) 校验 allowance 3) 估算 gas 4) 提交并跟踪 receipt
```

- 每个写操作都要处理：用户拒绝、余额不足、网络错误、pending 超时。
- 支付流程必须展示「链上交易不可撤销」提示与 BscScan 链接。

## 金额与时间

- 用 `formatUsdt(minor)` 展示，禁止 `Number(amount) / 1e18` 之类手算。
- 时间统一 UTC 存储、本地展示；倒计时基于服务端 `expiresAt`。

## 可访问性与性能

- 语义化标签、`alt`、`aria-label`、键盘可达；点击区 ≥ 44px。
- 图片 `loading="lazy"` + 固定宽高比；路由级代码分割；首屏不做重计算。
