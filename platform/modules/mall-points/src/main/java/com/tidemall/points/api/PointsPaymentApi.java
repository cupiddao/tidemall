package com.tidemall.points.api;

import java.util.UUID;

/**
 * 积分支付：订单下单直接扣积分，售后退款退回积分。
 */
public interface PointsPaymentApi {

    /** 订单金额（USDT 最小单位）折算所需积分。 */
    long pointsForUsdtMinor(long totalMinor);

    /** 下单扣积分（校验支付密码），失败抛业务异常；订单事务回滚时积分扣减一并回滚。 */
    void payOrder(UUID userId, long points, String paymentPassword, UUID orderId, String orderNo);

    /** 售后退款退回积分。 */
    void refundOrder(UUID userId, long points, UUID orderId, String orderNo);
}
