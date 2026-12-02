package com.tidemall.marketing.app;

import com.tidemall.catalog.api.CatalogApi;
import com.tidemall.marketing.domain.BannerRepository;
import com.tidemall.marketing.domain.Coupon;
import com.tidemall.marketing.domain.CouponClaim;
import com.tidemall.marketing.domain.CouponClaimRepository;
import com.tidemall.marketing.domain.CouponRepository;
import com.tidemall.marketing.domain.CouponType;
import com.tidemall.marketing.domain.FlashSale;
import com.tidemall.marketing.domain.FlashSaleItem;
import com.tidemall.marketing.domain.FlashSaleItemRepository;
import com.tidemall.marketing.domain.FlashSaleRepository;
import com.tidemall.marketing.domain.HomeFloorRepository;
import com.tidemall.marketing.api.MarketingApi;
import com.tidemall.marketing.api.MarketingErrorCode;
import com.tidemall.common.core.BizException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class MarketingServiceTest {

    @Mock
    private BannerRepository banners;
    @Mock
    private HomeFloorRepository floors;
    @Mock
    private FlashSaleRepository flashSales;
    @Mock
    private FlashSaleItemRepository flashSaleItems;
    @Mock
    private CouponRepository coupons;
    @Mock
    private CouponClaimRepository claims;
    @Mock
    private CatalogApi catalogApi;

    private MarketingService service;
    private final UUID userId = UUID.randomUUID();

    @BeforeEach
    void setUp() {
        service = new MarketingService(banners, floors, flashSales, flashSaleItems, coupons, claims, catalogApi);
    }

    @Test
    void claimIncrementsCouponAndPersistsClaim() {
        Coupon coupon = coupon(10);
        when(coupons.findById(coupon.getId())).thenReturn(Optional.of(coupon));
        when(claims.countByCouponIdAndUserId(coupon.getId(), userId)).thenReturn(0L);
        when(claims.existsByCouponIdAndUserId(coupon.getId(), userId)).thenReturn(true);
        when(coupons.save(any(Coupon.class))).thenAnswer(inv -> inv.getArgument(0));
        when(claims.save(any(CouponClaim.class))).thenAnswer(inv -> inv.getArgument(0));

        MarketingApi.CouponView view = service.claim(userId, coupon.getId());

        assertThat(coupon.getClaimed()).isEqualTo(1);
        assertThat(view.claimedByMe()).isTrue();
        assertThat(view.remaining()).isEqualTo(9);
        verify(claims).save(any(CouponClaim.class));
    }

    @Test
    void applyCouponComputesPercentDiscount() {
        Coupon coupon = coupon(100);
        CouponClaim claim = CouponClaim.claim(coupon.getId(), userId);
        when(coupons.findByCode(coupon.getCode())).thenReturn(Optional.of(coupon));
        when(claims.findFirstByCouponIdAndUserIdAndStatus(coupon.getId(), userId,
                com.tidemall.marketing.domain.CouponClaimStatus.UNUSED)).thenReturn(Optional.of(claim));

        MarketingApi.CouponApplication application = service.applyCoupon(userId, coupon.getCode(),
                100_000L, UUID.randomUUID(), List.of());

        assertThat(application.discountMinor()).isEqualTo(10_000L);
    }

    @Test
    void flashPriceUsesActiveSale() {
        Instant now = Instant.now();
        FlashSale sale = FlashSale.create("秒杀", now.minusSeconds(60), now.plusSeconds(3600));
        FlashSaleItem item = FlashSaleItem.create(sale.getId(), UUID.randomUUID(), UUID.randomUUID(),
                8_888L, 10_000L, 10, 0);
        when(flashSales.findByStatusOrderByStartsAtDesc(any())).thenReturn(List.of(sale));
        when(flashSaleItems.findBySaleIdInAndSkuIdOrderBySalePriceMinorAsc(List.of(sale.getId()),
                item.getSkuId())).thenReturn(List.of(item));

        assertThat(service.flashPrice(item.getSkuId())).contains(8_888L);
    }

    @Test
    void reserveFlashRejectsExhaustedStock() {
        Instant now = Instant.now();
        FlashSale sale = FlashSale.create("秒杀", now.minusSeconds(60), now.plusSeconds(3600));
        FlashSaleItem item = FlashSaleItem.create(sale.getId(), UUID.randomUUID(), UUID.randomUUID(),
                8_888L, 10_000L, 1, 1);
        when(flashSales.findByStatusOrderByStartsAtDesc(any())).thenReturn(List.of(sale));
        when(flashSaleItems.findBySaleIdInAndSkuIdOrderBySalePriceMinorAsc(List.of(sale.getId()),
                item.getSkuId())).thenReturn(List.of(item));
        when(flashSaleItems.reserve(item.getId(), 1)).thenReturn(0);

        assertThatThrownBy(() -> service.reserveFlash(item.getSkuId(), 1))
                .isInstanceOf(BizException.class)
                .extracting(e -> ((BizException) e).errorCode())
                .isEqualTo(MarketingErrorCode.MARKETING_FLASH_SOLD_OUT);
    }

    private Coupon coupon(int total) {
        Instant now = Instant.now();
        return Coupon.create("SAVE10", "满减券", CouponType.PERCENT, 1000, 10_000L, 50_000L, total, 1,
                null, null, now.minusSeconds(60), now.plusSeconds(3600));
    }
}
