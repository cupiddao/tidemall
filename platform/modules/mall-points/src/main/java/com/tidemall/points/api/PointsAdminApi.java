package com.tidemall.points.api;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

public interface PointsAdminApi {

    List<PointsApi.ProductView> listProducts();

    PointsApi.ProductView createProduct(CreateProductCommand command);

    PointsApi.ProductView changeProductStatus(UUID productId, ChangeStatusCommand command);

    PointsAdminView account(String wallet);

    PointsAdminView grant(GrantCommand command);

    List<LedgerView> ledger(UUID userId);

    List<PointsApi.RedemptionView> redemptions(UUID userId);

    record CreateProductCommand(@NotBlank @Size(max = 120) String title,
                                @Size(max = 200) String subtitle,
                                @NotBlank @Size(max = 512) String coverUrl,
                                @Min(1) long pointsPrice,
                                @NotNull @Min(1) Integer stock,
                                @Min(1) Integer perUserLimit,
                                Integer sort) {
    }

    record ChangeStatusCommand(@NotBlank String status) {
    }

    record GrantCommand(@NotBlank String wallet,
                        @Min(1) @Max(1_000_000) long points,
                        @Size(max = 200) String remark) {
    }

    record PointsAdminView(UUID userId,
                           String wallet,
                           String nickname,
                           long balance,
                           long earnedTotal,
                           long spentTotal) {
    }

    record LedgerView(UUID id,
                      String type,
                      long delta,
                      long balanceAfter,
                      String refType,
                      UUID refId,
                      String remark,
                      Instant createdAt) {
    }
}
