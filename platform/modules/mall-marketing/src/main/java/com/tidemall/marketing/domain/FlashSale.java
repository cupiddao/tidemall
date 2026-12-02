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
@Table(name = "flash_sale", schema = "marketing")
public class FlashSale extends BaseEntity {

    @Id
    private UUID id;

    @Column(nullable = false)
    private String title;

    @Column(name = "starts_at", nullable = false)
    private Instant startsAt;

    @Column(name = "ends_at", nullable = false)
    private Instant endsAt;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private MarketingStatus status;

    protected FlashSale() {
    }

    public static FlashSale create(String title, Instant startsAt, Instant endsAt) {
        FlashSale sale = new FlashSale();
        sale.id = UUID.randomUUID();
        sale.title = title;
        sale.startsAt = startsAt;
        sale.endsAt = endsAt;
        sale.status = MarketingStatus.ACTIVE;
        return sale;
    }

    public boolean isActive(Instant now) {
        return status == MarketingStatus.ACTIVE && !now.isBefore(startsAt) && now.isBefore(endsAt);
    }

    public UUID getId() {
        return id;
    }

    public String getTitle() {
        return title;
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
