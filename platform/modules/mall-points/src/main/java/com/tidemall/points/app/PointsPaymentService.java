package com.tidemall.points.app;

import com.tidemall.common.core.BizException;
import com.tidemall.common.core.CommonErrorCode;
import com.tidemall.identity.api.PaymentPasswordApi;
import com.tidemall.points.api.PointsPaymentApi;
import com.tidemall.points.domain.PointsAccount;
import com.tidemall.points.domain.PointsAccountRepository;
import com.tidemall.points.domain.PointsLedger;
import com.tidemall.points.domain.PointsLedgerRepository;
import com.tidemall.points.domain.PointsSetting;
import com.tidemall.points.domain.PointsSettingRepository;
import com.tidemall.points.api.PointsErrorCode;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigInteger;
import java.util.UUID;

@Service
public class PointsPaymentService implements PointsPaymentApi {

    private static final BigInteger SCALE = BigInteger.valueOf(1_000_000L);

    private final PointsSettingRepository settings;
    private final PointsAccountRepository accounts;
    private final PointsLedgerRepository ledgers;
    private final PaymentPasswordApi paymentPasswordApi;

    public PointsPaymentService(PointsSettingRepository settings, PointsAccountRepository accounts,
                                PointsLedgerRepository ledgers, PaymentPasswordApi paymentPasswordApi) {
        this.settings = settings;
        this.accounts = accounts;
        this.ledgers = ledgers;
        this.paymentPasswordApi = paymentPasswordApi;
    }

    @Override
    public long pointsForUsdtMinor(long totalMinor) {
        if (totalMinor <= 0) {
            throw new BizException(CommonErrorCode.VALIDATION_FAILED, "order amount must be positive");
        }
        int rate = settings.findSingleton().map(PointsSetting::getPointsPerUsdt).orElse(100);
        BigInteger numerator = BigInteger.valueOf(totalMinor).multiply(BigInteger.valueOf(rate));
        long points = numerator.add(SCALE).subtract(BigInteger.ONE).divide(SCALE).longValueExact();
        return Math.max(points, 1L);
    }

    @Override
    @Transactional
    public void payOrder(UUID userId, long points, String paymentPassword, UUID orderId, String orderNo) {
        if (userId == null || orderId == null || points <= 0) {
            throw new BizException(CommonErrorCode.VALIDATION_FAILED, "invalid points payment");
        }
        paymentPasswordApi.verify(userId, paymentPassword);
        PointsAccount account = accounts.findByIdForUpdate(userId)
                .orElseThrow(() -> new BizException(PointsErrorCode.POINTS_INSUFFICIENT, "积分不足"));
        if (account.getBalance() < points) {
            throw new BizException(PointsErrorCode.POINTS_INSUFFICIENT, "积分不足");
        }
        account.debit(points);
        accounts.save(account);
        ledgers.save(PointsLedger.redeem(userId, points, account.getBalance(), orderId,
                "积分支付订单 " + orderNo));
    }

    @Override
    @Transactional
    public void refundOrder(UUID userId, long points, UUID orderId, String orderNo) {
        if (userId == null || orderId == null || points <= 0) {
            throw new BizException(CommonErrorCode.VALIDATION_FAILED, "invalid points refund");
        }
        PointsAccount account = accounts.findByIdForUpdate(userId)
                .orElseThrow(() -> new BizException(PointsErrorCode.POINTS_USER_NOT_FOUND, "积分账户不存在"));
        account.refund(points);
        accounts.save(account);
        ledgers.save(PointsLedger.refund(userId, points, account.getBalance(), orderId,
                "订单退款 " + orderNo));
    }
}
