package com.tidemall.marketing.api;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

public interface MarketingAdminApi {

    MarketingApi.BannerView createBanner(CreateBannerCommand command);

    List<MarketingApi.BannerView> listBanners();

    MarketingApi.FloorView createFloor(CreateFloorCommand command);

    List<MarketingApi.FloorView> listFloors();

    MarketingApi.FlashSaleView createFlashSale(CreateFlashSaleCommand command);

    List<MarketingApi.FlashSaleView> listFlashSales();

    MarketingAdminView createCoupon(CreateCouponCommand command);

    List<MarketingAdminView> listCoupons();

    record CreateBannerCommand(@NotBlank @Size(max = 120) String title,
                               @NotBlank @Size(max = 512) String imageUrl,
                               @NotBlank String linkType,
                               @Size(max = 512) String linkValue,
                               Integer sort,
                               Instant startsAt,
                               Instant endsAt) {
    }

    record CreateFloorCommand(@NotBlank @Size(max = 64) String code,
                              @NotBlank @Size(max = 120) String title,
                              @Size(max = 200) String subtitle,
                              @NotBlank String floorType,
                              Map<String, Object> config,
                              Integer sort) {
    }

    record CreateFlashSaleCommand(@NotBlank @Size(max = 120) String title,
                                  @NotNull Instant startsAt,
                                  @NotNull Instant endsAt,
                                  @NotEmpty List<FlashSaleItemCommand> items) {
    }

    record FlashSaleItemCommand(@NotNull UUID skuId,
                                @Min(1) long salePriceMinor,
                                Long originalPriceMinor,
                                @Min(0) Integer stock,
                                Integer sort) {
    }

    record CreateCouponCommand(@NotBlank @Size(max = 32) String code,
                               @NotBlank @Size(max = 120) String name,
                               @NotBlank String type,
                               @Min(1) long value,
                               @Min(0) long minSpendMinor,
                               Long maxDiscountMinor,
                               @Min(1) int total,
                               @Min(1) @Max(10) int perUserLimit,
                               UUID merchantId,
                               UUID categoryId,
                               @NotNull Instant startsAt,
                               @NotNull Instant endsAt) {
    }

    record MarketingAdminView(UUID id,
                              String code,
                              String name,
                              String type,
                              long value,
                              long minSpendMinor,
                              Long maxDiscountMinor,
                              int total,
                              int claimed,
                              int perUserLimit,
                              UUID merchantId,
                              UUID categoryId,
                              Instant startsAt,
                              Instant endsAt,
                              String status) {
    }
}
