package com.tidemall.points.app;

import com.tidemall.catalog.api.CatalogApi;
import com.tidemall.common.core.BizException;
import com.tidemall.common.core.CommonErrorCode;
import com.tidemall.identity.api.PaymentPasswordApi;
import com.tidemall.points.api.PointsCatalogApi;
import com.tidemall.points.api.PointsErrorCode;
import com.tidemall.points.domain.PointsAccount;
import com.tidemall.points.domain.PointsAccountRepository;
import com.tidemall.points.domain.PointsCatalogRedemption;
import com.tidemall.points.domain.PointsCatalogRedemptionRepository;
import com.tidemall.points.domain.PointsLedger;
import com.tidemall.points.domain.PointsLedgerRepository;
import com.tidemall.points.domain.PointsSetting;
import com.tidemall.points.domain.PointsSettingRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigInteger;
import java.util.List;
import java.util.UUID;

@Service
public class PointsCatalogRedemptionService implements PointsCatalogApi {

    private static final int MAX_QUANTITY = 1_000_000;
    private static final BigInteger PRICE_SCALE = BigInteger.valueOf(1_000_000L);

    private final CatalogApi catalogApi;
    private final PointsSettingRepository settings;
    private final PointsCatalogRedemptionRepository redemptions;
    private final PointsAccountRepository accounts;
    private final PointsLedgerRepository ledgers;
    private final PaymentPasswordApi paymentPasswordApi;

    public PointsCatalogRedemptionService(CatalogApi catalogApi, PointsSettingRepository settings,
                                          PointsCatalogRedemptionRepository redemptions,
                                          PointsAccountRepository accounts, PointsLedgerRepository ledgers,
                                          PaymentPasswordApi paymentPasswordApi) {
        this.catalogApi = catalogApi;
        this.settings = settings;
        this.redemptions = redemptions;
        this.accounts = accounts;
        this.ledgers = ledgers;
        this.paymentPasswordApi = paymentPasswordApi;
    }

    @Override
    @Transactional
    public CatalogRedemptionView redeem(UUID userId, CatalogRedeemCommand command) {
        if (userId == null) {
            throw new BizException(CommonErrorCode.VALIDATION_FAILED, "userId is required");
        }
        if (command.quantity() < 1 || command.quantity() > MAX_QUANTITY) {
            throw new BizException(CommonErrorCode.VALIDATION_FAILED,
                    "兑换数量需在 1-" + MAX_QUANTITY + " 之间");
        }
        CatalogApi.SkuSnapshot sku = catalogApi.findSkuSnapshot(command.skuId())
                .orElseThrow(() -> new BizException(CommonErrorCode.VALIDATION_FAILED, "商品不存在"));
        if (!sku.spuId().equals(command.spuId())) {
            throw new BizException(CommonErrorCode.VALIDATION_FAILED, "商品与规格不匹配");
        }
        if (!"ACTIVE".equals(sku.skuStatus()) || !"ON_SALE".equals(sku.spuStatus())) {
            throw new BizException(CommonErrorCode.VALIDATION_FAILED, "商品已下架，暂不可兑换");
        }
        paymentPasswordApi.verify(userId, command.paymentPassword());
        int rate = settings.findSingleton().map(PointsSetting::getPointsPerUsdt).orElse(100);
        long unitPoints = unitPoints(sku.priceMinor(), rate);
        long total = Math.multiplyExact(unitPoints, command.quantity());
        PointsAccount account = accounts.findByIdForUpdate(userId).orElse(null);
        if (account == null || account.getBalance() < total) {
            throw new BizException(PointsErrorCode.POINTS_INSUFFICIENT, "积分不足");
        }
        account.debit(total);
        accounts.save(account);
        PointsCatalogRedemption redemption = redemptions.save(PointsCatalogRedemption.complete(
                userId, sku.spuId(), sku.skuId(), sku.spuTitle(), sku.skuTitle(), sku.imageUrl(),
                sku.priceMinor(), total, command.quantity()));
        ledgers.save(PointsLedger.catalogRedeem(userId, total, account.getBalance(),
                redemption.getId(), "积分兑换 " + sku.spuTitle() + " ×" + command.quantity()));
        return toView(redemption);
    }

    @Override
    @Transactional(readOnly = true)
    public List<CatalogRedemptionView> myRedemptions(UUID userId) {
        if (userId == null) {
            throw new BizException(CommonErrorCode.VALIDATION_FAILED, "userId is required");
        }
        return redemptions.findByUserIdOrderByCreatedAtDesc(userId).stream()
                .map(PointsCatalogRedemptionService::toView)
                .toList();
    }

    @Override
    public int pointsPerUsdt() {
        return settings.findSingleton().map(PointsSetting::getPointsPerUsdt).orElse(100);
    }

    private static long unitPoints(long priceMinor, int pointsPerUsdt) {
        BigInteger numerator = BigInteger.valueOf(priceMinor)
                .multiply(BigInteger.valueOf(pointsPerUsdt));
        long points = numerator.add(PRICE_SCALE).subtract(BigInteger.ONE)
                .divide(PRICE_SCALE).longValueExact();
        return Math.max(points, 1L);
    }

    private static String redemptionNo(UUID id) {
        return "RD" + id.toString().replace("-", "").substring(0, 12).toUpperCase();
    }

    private static CatalogRedemptionView toView(PointsCatalogRedemption redemption) {
        return new CatalogRedemptionView(redemption.getId(), redemptionNo(redemption.getId()),
                redemption.getSpuId(),
                redemption.getSkuId(), redemption.getSpuTitle(), redemption.getSkuTitle(),
                redemption.getCoverUrl(), redemption.getPointsCost(), redemption.getQuantity(),
                redemption.getStatus(), redemption.getCreatedAt());
    }
}
