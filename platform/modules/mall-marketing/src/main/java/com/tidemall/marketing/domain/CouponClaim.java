package com.tidemall.marketing.domain;

import com.tidemall.common.persistence.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "coupon_claim", schema = "marketing")
public class CouponClaim extends BaseEntity {

    @Id
    private UUID id;

    @Column(name = "coupon_id", nullable = false, updatable = false)
    private UUID couponId;

    @Column(name = "user_id", nullable = false, updatable = false)
    private UUID userId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private CouponClaimStatus status;

    @Column(name = "order_id")
    private UUID orderId;

    @Column(name = "used_at")
    private Instant usedAt;

    protected CouponClaim() {
    }

    public static CouponClaim claim(UUID couponId, UUID userId) {
        CouponClaim claim = new CouponClaim();
        claim.id = UUID.randomUUID();
        claim.couponId = couponId;
        claim.userId = userId;
        claim.status = CouponClaimStatus.UNUSED;
        return claim;
    }

    public void use(UUID orderId) {
        if (status == CouponClaimStatus.USED) {
            return;
        }
        this.status = CouponClaimStatus.USED;
        this.orderId = orderId;
        this.usedAt = Instant.now();
    }

    public UUID getId() {
        return id;
    }

    public UUID getCouponId() {
        return couponId;
    }

    public UUID getUserId() {
        return userId;
    }

    public CouponClaimStatus getStatus() {
        return status;
    }

    public UUID getOrderId() {
        return orderId;
    }

    public Instant getUsedAt() {
        return usedAt;
    }
}
