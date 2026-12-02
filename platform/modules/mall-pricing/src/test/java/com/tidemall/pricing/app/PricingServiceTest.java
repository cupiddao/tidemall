package com.tidemall.pricing.app;

import com.tidemall.catalog.api.CatalogApi;
import com.tidemall.common.core.BizException;
import com.tidemall.marketing.api.MarketingApi;
import com.tidemall.merchant.api.MerchantApi;
import com.tidemall.pricing.api.PricingApi;
import com.tidemall.pricing.api.PricingErrorCode;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class PricingServiceTest {

    @Mock
    private CatalogApi catalogApi;

    @Mock
    private MerchantApi merchantApi;

    @Mock
    private MarketingApi marketingApi;

    private PricingService service;

    @BeforeEach
    void setUp() {
        service = new PricingService(catalogApi, merchantApi, marketingApi);
    }

    @Test
    void quoteUsesServerPriceAndSnapshotsCommission() {
        UUID merchantId = UUID.randomUUID();
        UUID skuId = UUID.randomUUID();
        when(catalogApi.getSkuSnapshot(skuId)).thenReturn(snapshot(merchantId, skuId, 10_000_000L));
        when(merchantApi.get(merchantId)).thenReturn(merchant(merchantId, 500));
        when(marketingApi.flashPrice(any())).thenReturn(Optional.empty());

        PricingApi.Quote quote = service.quote(new PricingApi.QuoteCommand(
                List.of(new PricingApi.QuoteLine(skuId, 3))));

        assertThat(quote.merchantId()).isEqualTo(merchantId);
        assertThat(quote.subtotalMinor()).isEqualTo(30_000_000L);
        assertThat(quote.totalMinor()).isEqualTo(30_000_000L);
        assertThat(quote.commissionMinor()).isEqualTo(1_500_000L);
        assertThat(quote.items()).hasSize(1);
        assertThat(quote.items().getFirst().amountMinor()).isEqualTo(30_000_000L);
    }

    @Test
    void quoteRejectsMultipleMerchants() {
        UUID firstMerchant = UUID.randomUUID();
        UUID secondMerchant = UUID.randomUUID();
        UUID skuA = UUID.randomUUID();
        UUID skuB = UUID.randomUUID();
        when(catalogApi.getSkuSnapshot(skuA)).thenReturn(snapshot(firstMerchant, skuA, 100L));
        when(catalogApi.getSkuSnapshot(skuB)).thenReturn(snapshot(secondMerchant, skuB, 100L));
        when(merchantApi.get(firstMerchant)).thenReturn(merchant(firstMerchant, 500));

        assertThatThrownBy(() -> service.quote(new PricingApi.QuoteCommand(
                List.of(new PricingApi.QuoteLine(skuA, 1), new PricingApi.QuoteLine(skuB, 1)))))
                .isInstanceOf(BizException.class)
                .extracting(ex -> ((BizException) ex).errorCode())
                .isEqualTo(PricingErrorCode.PRICING_MULTI_MERCHANT);
    }

    @Test
    void quoteRejectsInactiveSku() {
        UUID merchantId = UUID.randomUUID();
        UUID skuId = UUID.randomUUID();
        when(catalogApi.getSkuSnapshot(skuId))
                .thenReturn(snapshot(merchantId, skuId, 100L, "ON_SALE", "DISABLED"));

        assertThatThrownBy(() -> service.quote(new PricingApi.QuoteCommand(
                List.of(new PricingApi.QuoteLine(skuId, 1)))))
                .isInstanceOf(BizException.class)
                .extracting(ex -> ((BizException) ex).errorCode())
                .isEqualTo(PricingErrorCode.PRICING_SKU_UNAVAILABLE);
    }

    @Test
    void quoteRejectsDuplicateSku() {
        UUID skuId = UUID.randomUUID();
        UUID merchantId = UUID.randomUUID();
        when(catalogApi.getSkuSnapshot(skuId)).thenReturn(snapshot(merchantId, skuId, 100L));
        when(merchantApi.get(merchantId)).thenReturn(merchant(merchantId, 500));
        assertThatThrownBy(() -> service.quote(new PricingApi.QuoteCommand(
                List.of(new PricingApi.QuoteLine(skuId, 1), new PricingApi.QuoteLine(skuId, 2)))))
                .isInstanceOf(BizException.class)
                .extracting(ex -> ((BizException) ex).errorCode())
                .isEqualTo(PricingErrorCode.PRICING_ITEM_INVALID);
    }

    private static CatalogApi.SkuSnapshot snapshot(UUID merchantId, UUID skuId, long price) {
        return snapshot(merchantId, skuId, price, "ON_SALE", "ACTIVE");
    }

    private static CatalogApi.SkuSnapshot snapshot(UUID merchantId, UUID skuId, long price,
                                                   String spuStatus, String skuStatus) {
        return new CatalogApi.SkuSnapshot(skuId, UUID.randomUUID(), merchantId, "商品", "规格",
                Map.of(), null, price, null, skuStatus, spuStatus);
    }

    private static MerchantApi.MerchantView merchant(UUID merchantId, int commissionBps) {
        return new MerchantApi.MerchantView(merchantId, UUID.randomUUID(), "声谷数码", "shenggu",
                "COMPANY", "ACTIVE", commissionBps,
                "0x0000000000000000000000000000000000000002", null, null, null, null, null);
    }
}
