package com.tidemall.points.api;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

public interface PointsApi {

    AccountView account(UUID userId);

    List<ProductView> products(UUID userIdOrNull);

    RedemptionView redeem(UUID userId, UUID productId, int quantity, String paymentPassword);

    List<RedemptionView> myRedemptions(UUID userId);

    TeamRedemptionsView teamRedemptions(UUID userId, int page, int size);

    TeamCatalogRedemptionsView teamCatalogRedemptions(UUID userId);

    record AccountView(UUID userId,
                       long balance,
                       long earnedTotal,
                       long spentTotal) {
    }

    record ProductView(UUID id,
                       String title,
                       String subtitle,
                       String coverUrl,
                       long pointsPrice,
                       int stock,
                       int exchanged,
                       int perUserLimit,
                       String status,
                       int sort,
                       Instant createdAt,
                       int redeemedByMe) {
    }

    record TeamRedemptionView(UUID id,
                              String redemptionNo,
                              UUID userId,
                              Long userNo,
                              String wallet,
                              String loginName,
                              String nickname,
                              String productTitle,
                              long pointsCost,
                              int quantity,
                              String status,
                              Instant createdAt) {
    }

    record TeamCatalogRedemptionView(UUID id,
                                     String redemptionNo,
                                     UUID userId,
                                     Long userNo,
                                     String wallet,
                                     String loginName,
                                     String nickname,
                                     String spuTitle,
                                     String skuTitle,
                                     int quantity,
                                     Instant createdAt) {
    }

    record TeamCatalogRedemptionsView(long teamSize,
                                      List<TeamCatalogRedemptionView> items) {
    }

    record TeamRedemptionsView(long teamSize,
                               List<TeamRedemptionView> items,
                               int page,
                               int size,
                               long total) {
    }

    record RedemptionView(UUID id,
                          String redemptionNo,
                          UUID productId,
                          String productTitle,
                          long pointsCost,
                          int quantity,
                          String status,
                          Instant createdAt) {
    }
}
