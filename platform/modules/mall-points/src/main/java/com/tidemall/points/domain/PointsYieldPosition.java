package com.tidemall.points.domain;

import com.tidemall.common.persistence.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Duration;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "yield_position", schema = "points")
public class PointsYieldPosition extends BaseEntity {

    public static final int PERIOD_DAYS = 10;
    public static final int TOTAL_PERIODS = 18;
    public static final int TOTAL_DAYS = PERIOD_DAYS * TOTAL_PERIODS;

    @Id
    private UUID id;

    @Column(name = "redemption_id", nullable = false, unique = true)
    private UUID redemptionId;

    @Column(name = "user_id", nullable = false)
    private UUID userId;

    @Column(name = "product_title", nullable = false)
    private String productTitle;

    @Column(nullable = false)
    private long principal;

    @Column(name = "yield_remainder", nullable = false)
    private long yieldRemainder;

    @Column(name = "periods_paid", nullable = false)
    private int periodsPaid;

    @Column(name = "total_yield", nullable = false)
    private long totalYield;

    @Column(name = "starts_at", nullable = false)
    private Instant startsAt;

    @Column(name = "next_payout_at", nullable = false)
    private Instant nextPayoutAt;

    @Column(name = "ends_at", nullable = false)
    private Instant endsAt;

    @Column(name = "period_seconds", nullable = false)
    private long periodSeconds;

    @Column(name = "total_periods", nullable = false)
    private int totalPeriods;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private PointsYieldStatus status;

    protected PointsYieldPosition() {
    }

    public static PointsYieldPosition start(UUID userId, UUID redemptionId, String productTitle,
                                           long principal, Instant now) {
        return start(userId, redemptionId, productTitle, principal, now,
                Duration.ofDays(PERIOD_DAYS), TOTAL_PERIODS);
    }

    public static PointsYieldPosition start(UUID userId, UUID redemptionId, String productTitle,
                                           long principal, Instant now, Duration period,
                                           int totalPeriods) {
        if (principal <= 0) {
            throw new IllegalArgumentException("principal must be positive");
        }
        PointsYieldPosition position = new PointsYieldPosition();
        position.id = UUID.randomUUID();
        position.redemptionId = redemptionId;
        position.userId = userId;
        position.productTitle = productTitle;
        position.principal = principal;
        position.yieldRemainder = 0;
        position.periodsPaid = 0;
        position.totalYield = 0;
        position.startsAt = now;
        position.periodSeconds = period.toSeconds();
        position.totalPeriods = totalPeriods;
        position.nextPayoutAt = now.plus(period);
        position.endsAt = now.plus(period.multipliedBy(totalPeriods));
        position.status = PointsYieldStatus.ACTIVE;
        return position;
    }

    public void payPeriod(long amount, long remainder) {
        if (status != PointsYieldStatus.ACTIVE) {
            return;
        }
        if (amount < 0 || remainder < 0) {
            throw new IllegalArgumentException("yield amount/remainder must not be negative");
        }
        this.periodsPaid += 1;
        this.totalYield = Math.addExact(totalYield, amount);
        this.yieldRemainder = remainder;
        this.nextPayoutAt = nextPayoutAt.plus(Duration.ofSeconds(periodSeconds));
        if (periodsPaid >= totalPeriods) {
            this.status = PointsYieldStatus.FINISHED;
        }
    }

    public boolean isActive() {
        return status == PointsYieldStatus.ACTIVE;
    }

    public long getPeriodSeconds() {
        return periodSeconds;
    }

    public int getTotalPeriods() {
        return totalPeriods;
    }

    public UUID getId() {
        return id;
    }

    public UUID getRedemptionId() {
        return redemptionId;
    }

    public UUID getUserId() {
        return userId;
    }

    public String getProductTitle() {
        return productTitle;
    }

    public long getPrincipal() {
        return principal;
    }

    public long getYieldRemainder() {
        return yieldRemainder;
    }

    public int getPeriodsPaid() {
        return periodsPaid;
    }

    public long getTotalYield() {
        return totalYield;
    }

    public Instant getStartsAt() {
        return startsAt;
    }

    public Instant getNextPayoutAt() {
        return nextPayoutAt;
    }

    public Instant getEndsAt() {
        return endsAt;
    }

    public PointsYieldStatus getStatus() {
        return status;
    }
}
