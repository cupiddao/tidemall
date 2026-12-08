package com.tidemall.points.api;

import com.tidemall.common.core.PageResult;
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

    PointsApi.ProductView updateProduct(UUID productId, UpdateProductCommand command);

    /** 逻辑删除：仅置 deleted_at，不物理删除。 */
    void deleteProduct(UUID productId);

    PointsAdminView account(String wallet);

    PointsAdminView grant(GrantCommand command);

    List<LedgerView> ledger(UUID userId);

    PageResult<AdminRedemptionView> searchRedemptions(String keyword,
                                                     String teamOf,
                                                     UUID productId,
                                                     String status,
                                                     Instant createdFrom,
                                                     Instant createdTo,
                                                     int page,
                                                     int size);

    TeamSummaryView teamSummary(String identifier);

    TeamMembersView teamMembers(String identifier, int page, int size);

    PageResult<AdminGrantView> searchGrants(String keyword, Instant createdFrom, Instant createdTo,
                                            int page, int size);

    PageResult<AdminYieldView> searchYields(String keyword, Instant createdFrom, Instant createdTo,
                                            int page, int size);

    record AdminGrantView(UUID id,
                          UUID userId,
                          Long userNo,
                          String wallet,
                          String loginName,
                          String nickname,
                          long points,
                          long balanceAfter,
                          String remark,
                          Instant createdAt) {
    }

    record TeamMemberView(UUID userId,
                          Long userNo,
                          String wallet,
                          String loginName,
                          String nickname,
                          List<String> roles) {
    }

    record TeamMembersView(TeamMemberView owner,
                           long teamSize,
                           int page,
                           int size,
                           List<TeamMemberView> items) {
    }

    record TeamSummaryView(UUID ownerId,
                           String wallet,
                           String loginName,
                           String nickname,
                           long teamSize) {
    }

    record CreateProductCommand(@NotBlank @Size(max = 120) String title,
                                @Size(max = 200) String subtitle,
                                @Size(max = 400_000) String coverUrl,
                                @Min(1) long pointsPrice,
                                @NotNull @Min(1) Integer stock,
                                @Min(1) Integer perUserLimit,
                                Integer sort) {
    }

    record ChangeStatusCommand(@NotBlank String status) {
    }

    record UpdateProductCommand(@NotBlank @Size(max = 120) String title,
                                @Size(max = 200) String subtitle,
                                @Size(max = 400_000) String coverUrl,
                                @Min(1) long pointsPrice,
                                @NotNull @Min(0) Integer stock,
                                @Min(1) Integer perUserLimit,
                                Integer sort) {
    }

    record GrantCommand(@NotBlank String identifier,
                        @Min(1) @Max(1_000_000) long points,
                        @Size(max = 200) String remark) {
    }

    record AdminYieldView(UUID id,
                          String redemptionNo,
                          UUID userId,
                          Long userNo,
                          String wallet,
                          String loginName,
                          String nickname,
                          String productTitle,
                          long points,
                          String remark,
                          Instant createdAt) {
    }

    record AdminRedemptionView(UUID id,
                               String redemptionNo,
                               UUID userId,
                               Long userNo,
                               String wallet,
                               String loginName,
                               String nickname,
                               UUID productId,
                               String productTitle,
                               long pointsCost,
                               int quantity,
                               String status,
                               Instant createdAt) {
    }

    record PointsAdminView(UUID userId,
                           Long userNo,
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
