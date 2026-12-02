package com.tidemall.marketing.domain;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface CouponClaimRepository {
    CouponClaim save(CouponClaim claim);
    Optional<CouponClaim> findFirstByCouponIdAndUserIdAndStatus(UUID couponId, UUID userId,
                                                               CouponClaimStatus status);

    long countByCouponIdAndUserId(UUID couponId, UUID userId);
    List<CouponClaim> findByUserIdAndStatusOrderByCreatedAtDesc(UUID userId, CouponClaimStatus status);
    boolean existsByCouponIdAndUserId(UUID couponId, UUID userId);

    int markUsed(UUID claimId, UUID orderId, Instant usedAt);
}
