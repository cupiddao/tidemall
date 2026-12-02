# 05 · UI / 交互规范

> 参考站 `mall.hmhmy.cn` 的产品形态：**移动端 H5 商城（PWA）**、橙红渐变品牌色、开屏 Logo、
> 底部四 Tab、首页 Banner + 类目宫格 + 秒杀横滑 + 双列瀑布流。我们复刻其**信息架构与版式语言**，
> 品牌、文案、图片、商品数据全部自建（不复制对方素材与商品内容）。

## 1. 设计令牌（Design Tokens）

```css
/* packages/ui/src/tokens.css */
:root {
  --brand-500: #ff4d2e;      /* 主色（参考站主色） */
  --brand-600: #e83f22;
  --brand-gradient: linear-gradient(160deg, #ff7a3d 0%, #ff3d5a 100%);
  --bg-page: #f6f7f9;
  --bg-card: #ffffff;
  --text-1: #1a1a1a;
  --text-2: #666666;
  --text-3: #999999;
  --price: #ff3d2e;          /* 价格色，比主色更红 */
  --success: #16a34a;
  --warning: #f59e0b;
  --radius-sm: 8px;
  --radius-md: 12px;
  --radius-lg: 16px;
  --radius-pill: 999px;
  --shadow-card: 0 2px 12px rgba(0, 0, 0, .06);
  --tabbar-h: 56px;
  --safe-bottom: env(safe-area-inset-bottom, 0px);
  --font-sans: "PingFang SC", "HarmonyOS Sans", "Microsoft YaHei", system-ui, sans-serif;
}
```

- 移动端栅格：设计宽度 **375px**，页面左右留白 12px，卡片间距 8px；图片比例 1:1（列表）/ 1:1（详情主图）。
- 圆角：卡片 12px，按钮 pill，图片 8px；阴影极轻。
- 字阶：`12 / 13 / 14 / 16 / 20 / 24`；价格用 `700` 字重 + `¥`/`$` 小号。
- 深浅色：MVP 只做浅色；变量预留 `[data-theme="dark"]`。
- 动效：≤ 200ms `ease-out`；骨架屏优先于 spinner；开屏渐变淡出 400ms（参考站同款节奏）。

## 2. 移动端（DApp）页面

| # | 页面 | 路径 | 关键内容 |
| --- | --- | --- | --- |
| M01 | 开屏 | - | 品牌 Logo + slogan，1.2s 后进入首页（首屏数据已预取） |
| M02 | 首页 | `/` | 顶部搜索胶囊（含扫码位）、Banner 轮播、10 宫格类目、秒杀横滑（倒计时）、双列瀑布流（无限滚动） |
| M03 | 分类 | `/category` | 左侧一级类目竖排 + 右侧二级宫格/品牌墙 |
| M04 | 搜索 | `/search` | 历史/热搜、结果列表（价格/销量/最新排序）、筛选抽屉 |
| M05 | 商品详情 | `/product/:id` | 主图轮播、价格区（USDT + 估算法币）、标题、销量、商户卡、规格选择、图文详情、底部购买栏 |
| M06 | SKU 弹层 | - | 规格矩阵、数量、库存、实时合计 |
| M07 | 购物车 | `/cart` | 按商户分组、勾选、数量步进、失效商品、合计 + 去结算 |
| M08 | 确认订单 | `/checkout` | 收货地址、商品清单、备注、费用明细、支付倒计时 |
| M09 | 支付 | `/pay/:orderNo` | 链选择（BSC）、USDT 余额、`approve + pay` 两步状态、二维码/深链唤起钱包、确认中动画 |
| M10 | 订单列表 | `/orders` | Tab：全部/待付款/待发货/待收货/已完成/售后；卡片含倒计时与主操作 |
| M11 | 订单详情 | `/orders/:no` | 状态时间轴、链上交易（BscScan 链接）、物流、金额明细 |
| M12 | 售后 | `/aftersale/:no` | 原因、凭证上传、退款进度（链上确认状态） |
| M13 | 我的 | `/me` | 钱包地址（可复制/切换）、订单入口宫格、商户入驻入口、设置 |
| M14 | 商户入驻 | `/apply` | 类型选择、资料表单、保证金说明、审核状态 |
| M15 | 钱包连接 | 全局弹层 | 已安装钱包列表 / WalletConnect 二维码 / 切换到 BSC 网络引导 |

**底部 Tab**：首页 / 分类 / 购物车（带角标）/ 我的。
**空状态**：插画 + 一句引导 + 主按钮；**加载**：骨架屏；**错误**：可重试卡片 + traceId。

## 3. PC 平台后台（admin）

布局：左侧 200px 深色导航（可折叠）+ 顶部面包屑/通知/账号；主区 `Card` 包裹表格；主色 `#ff4d2e`。

| 模块 | 页面 |
| --- | --- |
| 工作台 | 核心指标（GMV、订单数、支付成功率、待审商户）、趋势图、待办 |
| 商户 | 入驻审核、商户列表、费率调整、冻结/解冻 |
| 商品 | 类目树、属性模板、SPU 审核、违规下架 |
| 订单 | 订单查询、详情、仲裁（退款裁定）、导出 |
| 财务 | 支付流水、链上交易核查、结算批次、提现审批、对账差异 |
| 营销 | Banner、首页楼层、秒杀场次、优惠券 |
| 系统 | 管理员、角色权限、操作审计、参数配置（费率/确认数/释放延迟） |

## 4. PC 商户后台（merchant）

| 模块 | 页面 |
| --- | --- |
| 工作台 | 今日 GMV / 订单 / 待发货 / 可结算余额（USDT） |
| 商品 | 商品列表、编辑器（SPU + 多 SKU 矩阵、图片、详情富文本）、上下架 |
| 库存 | SKU 库存批量维护、预警 |
| 订单 | 待发货/全部、批量发货、备注 |
| 售后 | 退款审批、举证、进度 |
| 结算 | 账本流水、可提现余额、提现记录（链上 tx） |
| 店铺 | 基本信息、收款地址（需二次签名确认）、员工与权限 |

## 5. 组件与实现约定

- **PC**：Ant Design 5 + `ConfigProvider` 主题令牌（`colorPrimary: #ff4d2e`）；表格统一 `useTableQuery` 封装分页/筛选/URL 同步。
- **移动端**：Tailwind 4 + 自研轻组件（`ProductCard`、`PriceTag`、`TabBar`、`SkuSheet`、`Countdown`），禁止引入重型 UI 库。
- **金额展示**：`formatUsdt(minor)` → `$12.90`；法币估算显示 `≈ ¥93.4`，标注「参考价，以 USDT 结算」。
- **链上交互**：所有写操作必须 ① 检查 `chainId` ② 检查 USDT `allowance` ③ 展示 Gas 估算 ④ 失败给出可读原因（用户拒绝/余额不足/网络错误）。
- **可访问性**：对比度 ≥ 4.5:1；可点击区域 ≥ 44×44；图片 `alt`；表单 label 关联。
- **埋点**：`page_view`、`product_view`、`add_to_cart`、`begin_checkout`、`wallet_connect`、`pay_submit`、`pay_confirmed`。

## 6. 文案基线

- 语气：短句、动词开头、不卖萌；支付相关文案必须写明「链上交易不可撤销」。
- 错误码 → 人话映射维护在 `packages/shared/src/errors.ts`，禁止把后端英文直接透出。
