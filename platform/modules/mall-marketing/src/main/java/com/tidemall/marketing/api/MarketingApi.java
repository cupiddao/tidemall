package com.tidemall.marketing.api;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

public interface MarketingApi {

    HomeView home(UUID userId);

    List<BannerView> activeBanners();

    List<FlashSaleView> activeFlashSales();

    List<CouponView> activeCoupons(UUID userId);

    CouponView claim(UUID userId, UUID couponId);

    List<CouponClaimView> myCoupons(UUID userId, String status);

    CouponApplication applyCoupon(UUID userId, String code, long subtotalMinor, UUID merchantId,
                                  List<UUID> spuIds);

    void redeemCoupon(UUID userId, String code, UUID orderId);

    Optional<Long> flashPrice(UUID skuId);

    void reserveFlash(UUID skuId, int qty);

    void releaseFlash(UUID skuId, int qty);

    record HomeView(List<BannerView> banners,
                    List<FloorView> floors,
                    List<FlashSaleView> flashSales,
                    List<CouponView> coupons) {
    }

    record BannerView(UUID id, String title, String imageUrl, String linkType, String linkValue, int sort) {
    }

    record FloorView(UUID id, String code, String title, String subtitle, String floorType,
                     Map<String, Object> config, int sort) {
    }

    record FlashSaleView(UUID id, String title, Instant startsAt, Instant endsAt, List<FlashSaleItemView> items) {
    }

    record FlashSaleItemView(UUID spuId,
                             UUID skuId,
                             String spuTitle,
                             String coverUrl,
                             long salePriceMinor,
                             Long originalPriceMinor,
                             int stock,
                             int sold,
                             int sort) {
    }

    record CouponView(UUID id,
                      String code,
                      String name,
                      String type,
                      long value,
                      long minSpendMinor,
                      Long maxDiscountMinor,
                      Instant startsAt,
                      Instant endsAt,
                      int remaining,
                      boolean claimedByMe) {
    }

    record CouponApplication(UUID couponId, String code, long discountMinor) {
    }

    record CouponClaimView(UUID id,
                           UUID couponId,
                           String code,
                           String name,
                           String type,
                           long value,
                           long minSpendMinor,
                           Long maxDiscountMinor,
                           String status,
                           Instant claimedAt,
                           Instant usedAt) {
    }
}
