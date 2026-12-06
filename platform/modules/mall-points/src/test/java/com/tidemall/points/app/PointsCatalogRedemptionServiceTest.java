package com.tidemall.points.app;

import com.tidemall.catalog.api.CatalogApi;
import com.tidemall.common.core.BizException;
import com.tidemall.identity.api.PaymentPasswordApi;
import com.tidemall.points.api.PointsCatalogApi;
import com.tidemall.points.domain.PointsAccount;
import com.tidemall.points.domain.PointsAccountRepository;
import com.tidemall.points.domain.PointsCatalogRedemption;
import com.tidemall.points.domain.PointsCatalogRedemptionRepository;
import com.tidemall.points.domain.PointsLedger;
import com.tidemall.points.domain.PointsLedgerRepository;
import com.tidemall.points.domain.PointsSetting;
import com.tidemall.points.domain.PointsSettingRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class PointsCatalogRedemptionServiceTest {

    @Mock
    private CatalogApi catalogApi;
    @Mock
    private PointsSettingRepository settings;
    @Mock
    private PointsCatalogRedemptionRepository redemptions;
    @Mock
    private PointsAccountRepository accounts;
    @Mock
    private PointsLedgerRepository ledgers;
    @Mock
    private PaymentPasswordApi paymentPasswordApi;

    private PointsCatalogRedemptionService service;
    private final UUID userId = UUID.randomUUID();
    private final UUID spuId = UUID.randomUUID();
    private final UUID skuId = UUID.randomUUID();

    @BeforeEach
    void setUp() {
        service = new PointsCatalogRedemptionService(catalogApi, settings, redemptions, accounts, ledgers,
                paymentPasswordApi);
    }

    private CatalogApi.SkuSnapshot sku(long priceMinor) {
        return new CatalogApi.SkuSnapshot(skuId, spuId, UUID.randomUUID(), "蓝牙耳机", "白色", Map.of(),
                "/icons/icon.svg", priceMinor, null, "ACTIVE", "ON_SALE");
    }

    @Test
    void redeemsCatalogProductWithCurrentRate() {
        PointsSetting setting = PointsSetting.initial();
        setting.changePointsPerUsdt(100);
        PointsAccount account = PointsAccount.open(userId);
        account.credit(1000);
        when(catalogApi.findSkuSnapshot(skuId)).thenReturn(Optional.of(sku(2_500_000)));
        when(settings.findSingleton()).thenReturn(Optional.of(setting));
        when(accounts.findByIdForUpdate(userId)).thenReturn(Optional.of(account));
        when(accounts.save(any(PointsAccount.class))).thenAnswer(inv -> inv.getArgument(0));
        when(redemptions.save(any(PointsCatalogRedemption.class))).thenAnswer(inv -> inv.getArgument(0));
        when(ledgers.save(any(PointsLedger.class))).thenAnswer(inv -> inv.getArgument(0));

        PointsCatalogApi.CatalogRedemptionView view = service.redeem(userId,
                new PointsCatalogApi.CatalogRedeemCommand(spuId, skuId, 2, "123456"));

        // 2.5 USDT × 100 积分/USDT = 250 积分/件，2 件 = 500
        assertThat(view.pointsCost()).isEqualTo(500);
        assertThat(view.quantity()).isEqualTo(2);
        assertThat(account.getBalance()).isEqualTo(500);
        ArgumentCaptor<PointsLedger> captor = ArgumentCaptor.forClass(PointsLedger.class);
        verify(ledgers).save(captor.capture());
        assertThat(captor.getValue().getDelta()).isEqualTo(-500);
        assertThat(captor.getValue().getRefType()).isEqualTo("CATALOG_REDEMPTION");
    }

    @Test
    void rejectsWhenBalanceInsufficient() {
        PointsSetting setting = PointsSetting.initial();
        PointsAccount account = PointsAccount.open(userId);
        account.credit(100);
        when(catalogApi.findSkuSnapshot(skuId)).thenReturn(Optional.of(sku(2_500_000)));
        when(settings.findSingleton()).thenReturn(Optional.of(setting));
        when(accounts.findByIdForUpdate(userId)).thenReturn(Optional.of(account));

        assertThatThrownBy(() -> service.redeem(userId,
                new PointsCatalogApi.CatalogRedeemCommand(spuId, skuId, 1, "123456")))
                .isInstanceOf(BizException.class);
    }

    @Test
    void rejectsInactiveSku() {
        CatalogApi.SkuSnapshot inactive = new CatalogApi.SkuSnapshot(skuId, spuId, UUID.randomUUID(),
                "蓝牙耳机", "白色", Map.of(), "/icons/icon.svg", 100, null, "INACTIVE", "ON_SALE");
        when(catalogApi.findSkuSnapshot(skuId)).thenReturn(Optional.of(inactive));

        assertThatThrownBy(() -> service.redeem(userId,
                new PointsCatalogApi.CatalogRedeemCommand(spuId, skuId, 1, "123456")))
                .isInstanceOfSatisfying(BizException.class,
                        ex -> assertThat(ex.getMessage()).contains("已下架"));
    }

    @Test
    void listsMyRedemptions() {
        PointsCatalogRedemption redemption = PointsCatalogRedemption.complete(userId, spuId, skuId,
                "蓝牙耳机", "白色", "/icons/icon.svg", 100, 100, 1);
        when(redemptions.findByUserIdOrderByCreatedAtDesc(userId)).thenReturn(List.of(redemption));

        List<PointsCatalogApi.CatalogRedemptionView> items = service.myRedemptions(userId);

        assertThat(items).hasSize(1);
        assertThat(items.get(0).spuTitle()).isEqualTo("蓝牙耳机");
    }

    @Test
    void pointsPerUsdtDefaultsTo100() {
        when(settings.findSingleton()).thenReturn(Optional.empty());
        assertThat(service.pointsPerUsdt()).isEqualTo(100);
    }
}
