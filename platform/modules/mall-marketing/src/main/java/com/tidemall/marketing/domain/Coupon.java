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
@Table(name = "coupon", schema = "marketing")
public class Coupon extends BaseEntity {

    @Id
    private UUID id;

    @Column(nullable = false, unique = true)
    private String code;

    @Column(nullable = false)
    private String name;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private CouponType type;

    @Column(nullable = false)
    private long value;

    @Column(name = "min_spend_minor", nullable = false)
    private long minSpendMinor;

    @Column(name = "max_discount_minor")
    private Long maxDiscountMinor;

    @Column(nullable = false)
    private int total;

    @Column(nullable = false)
    private int claimed;

    @Column(name = "per_user_limit", nullable = false)
    private int perUserLimit;

    @Column(name = "merchant_id")
    private UUID merchantId;

    @Column(name = "category_id")
    private UUID categoryId;

    @Column(name = "starts_at", nullable = false)
    private Instant startsAt;

    @Column(name = "ends_at", nullable = false)
    private Instant endsAt;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private MarketingStatus status;

    protected Coupon() {
    }

    public static Coupon create(String code, String name, CouponType type, long value, long minSpendMinor,
                                Long maxDiscountMinor, int total, int perUserLimit, UUID merchantId,
                                UUID categoryId, Instant startsAt, Instant endsAt) {
        Coupon coupon = new Coupon();
        coupon.id = UUID.randomUUID();
        coupon.code = code;
        coupon.name = name;
        coupon.type = type;
        coupon.value = value;
        coupon.minSpendMinor = minSpendMinor;
        coupon.maxDiscountMinor = maxDiscountMinor;
        coupon.total = total;
        coupon.claimed = 0;
        coupon.perUserLimit = perUserLimit;
        coupon.merchantId = merchantId;
        coupon.categoryId = categoryId;
        coupon.startsAt = startsAt;
        coupon.endsAt = endsAt;
        coupon.status = MarketingStatus.ACTIVE;
        return coupon;
    }

    public boolean isActive(Instant now) {
        return status == MarketingStatus.ACTIVE && !now.isBefore(startsAt) && now.isBefore(endsAt);
    }

    public boolean hasRemaining() {
        return claimed < total;
    }

    public void claim() {
        if (!hasRemaining()) {
            throw new IllegalStateException("coupon sold out");
        }
        this.claimed++;
    }

    public long discountFor(long subtotalMinor) {
        long discount = type == CouponType.FIXED
                ? value
                : Math.multiplyExact(subtotalMinor, value) / 10_000L;
        if (maxDiscountMinor != null && discount > maxDiscountMinor) {
            discount = maxDiscountMinor;
        }
        return Math.min(discount, subtotalMinor);
    }

    public UUID getId() {
        return id;
    }

    public String getCode() {
        return code;
    }

    public String getName() {
        return name;
    }

    public CouponType getType() {
        return type;
    }

    public long getValue() {
        return value;
    }

    public long getMinSpendMinor() {
        return minSpendMinor;
    }

    public Long getMaxDiscountMinor() {
        return maxDiscountMinor;
    }

    public int getTotal() {
        return total;
    }

    public int getClaimed() {
        return claimed;
    }

    public int getPerUserLimit() {
        return perUserLimit;
    }

    public UUID getMerchantId() {
        return merchantId;
    }

    public UUID getCategoryId() {
        return categoryId;
    }

    public Instant getStartsAt() {
        return startsAt;
    }

    public Instant getEndsAt() {
        return endsAt;
    }

    public MarketingStatus getStatus() {
        return status;
    }
}
