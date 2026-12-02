# 支付上线检查单

## 合约
- [ ] `payOrder` 重放 revert；`deadline` 生效；`paused` 生效
- [ ] `fee <= amount`，`feeBps <= 1000`
- [ ] 退款仅未释放；提现仅已释放；商户余额不为负
- [ ] `SafeERC20` + `nonReentrant` + CEI
- [ ] 管理员是 Safe 多签；`REFUND_ROLE` 与 `RELAYER_ROLE` 分离
- [ ] Foundry 覆盖：重复支付、过期、越权、暂停、退款后提现、1 wei 边界

## 后端
- [ ] `orderKey` 唯一索引；`payment_intent` 状态 CAS
- [ ] 金额单位统一 `*_minor`；`chainAmount` 只由工具生成
- [ ] 事件唯一键 + 重组回滚
- [ ] 确认数阈值可配置；低于阈值不发货
- [ ] 超时订单可正确释放库存

## 前端
- [ ] 切链引导；错误的 chainId 阻断支付
- [ ] approve → pay 两步都有 loading/失败/重试
- [ ] 显示「链上交易不可撤销」与 BscScan 链接
- [ ] 轮询订单状态而非只看 receipt

## 运维
- [ ] RPC 主备切换演练
- [ ] 支付降级开关（暂停下单/暂停支付）
- [ ] 每日对账 + 差异告警
- [ ] 合约地址、ABI、chainId 三者一致性校验
