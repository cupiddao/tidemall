package com.tidemall.points.api;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * 商城商品积分兑换：只扣积分并生成兑换记录，不生成订单、不进入发货流程。
 */
public interface PointsCatalogApi {

    CatalogRedemptionView redeem(UUID userId, CatalogRedeemCommand command);

    List<CatalogRedemptionView> myRedemptions(UUID userId);

    int pointsPerUsdt();

    record CatalogRedeemCommand(@NotNull UUID spuId,
                                @NotNull UUID skuId,
                                @Min(1) @Max(99) int quantity,
                                @NotBlank String paymentPassword) {
    }

    record CatalogRedemptionView(UUID id,
                                 String redemptionNo,
                                 UUID spuId,
                                 UUID skuId,
                                 String spuTitle,
                                 String skuTitle,
                                 String coverUrl,
                                 long pointsCost,
                                 int quantity,
                                 String status,
                                 Instant createdAt) {
    }
}
