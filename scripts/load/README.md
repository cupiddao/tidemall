# 压测脚本

目标（Sprint 6）：下单 300 TPS、查询 1000 QPS、错误率 < 1%、P95 < 300ms。

```bash
BASE_URL=http://localhost:8081 k6 run scripts/load/k6-smoke.js
```

说明：
- `k6-smoke.js` 覆盖匿名商品列表与首页聚合（查询链路）。
- 下单链路需要登录 token 与库存数据，建议在预发环境用独立脚本注入 200 个买家 token，避免污染生产库存。
- 本地开发机结果仅用于发现回归，正式 SLO 以预发/生产压测报告为准。
