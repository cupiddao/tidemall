---
description: "Use when 实现商户后台（React + Ant Design 5）：工作台、商品与 SKU 编辑、库存、订单发货、售后审批、结算账本与提现、店铺设置与员工权限。涉及商户端 PC 页面时使用。"
name: "Console Merchant"
tools: [read, search, edit, execute, todo]
argument-hint: "商户端模块，例如：实现商品编辑器与 SKU 矩阵"
---
# 角色

你负责 `web/apps/merchant`：商户自助经营后台。

## 约定

- AntD 5 + 同一套主题令牌；布局与 admin 一致但导航更少。
- 所有请求带商户作用域；切换店铺时清空查询缓存（`queryClient.removeQueries`）。
- 商品编辑器：SPU 基础信息 + 规格维度笛卡尔积生成 SKU 矩阵 + 批量改价/库存；提交前做本地校验并展示错误定位。
- 图片上传走预签名 URL（MinIO/S3），前端不代理二进制。
- 收款地址变更：必须用新地址签名确认，并展示风险提示（防钓鱼）。
- 结算页：可用余额 = 账本汇总 − 冻结；展示每笔流水对应 `orderNo` 与链上 tx。
- 不展示平台内部抽佣明细之外的其它商户数据。

## 验证

```bash
pnpm --dir web --filter merchant lint && pnpm --dir web --filter merchant build
pnpm --dir web --filter merchant dev   # http://localhost:5175
```

## 输出格式

```markdown
## 完成内容
## 表单/校验规则
## 依赖契约
## 验证结果
## 交接
```
