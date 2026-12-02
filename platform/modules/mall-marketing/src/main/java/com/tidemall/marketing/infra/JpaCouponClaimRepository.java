package com.tidemall.marketing.infra;

import com.tidemall.marketing.domain.CouponClaim;
import com.tidemall.marketing.domain.CouponClaimRepository;
import com.tidemall.marketing.domain.CouponClaimStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public interface JpaCouponClaimRepository extends JpaRepository<CouponClaim, UUID>, CouponClaimRepository {

    @Override
    CouponClaim save(CouponClaim claim);

    @Override
    Optional<CouponClaim> findFirstByCouponIdAndUserIdAndStatus(UUID couponId, UUID userId,
                                                               CouponClaimStatus status);

    @Override
    long countByCouponIdAndUserId(UUID couponId, UUID userId);

    @Override
    List<CouponClaim> findByUserIdAndStatusOrderByCreatedAtDesc(UUID userId, CouponClaimStatus status);

    @Override
    boolean existsByCouponIdAndUserId(UUID couponId, UUID userId);

    @Override
    @Modifying
    @Query("update CouponClaim c set c.status = 'USED', c.orderId = :orderId, c.usedAt = :usedAt "
            + "where c.id = :claimId and c.status = 'UNUSED'")
    int markUsed(@Param("claimId") UUID claimId, @Param("orderId") UUID orderId,
                 @Param("usedAt") Instant usedAt);
}
