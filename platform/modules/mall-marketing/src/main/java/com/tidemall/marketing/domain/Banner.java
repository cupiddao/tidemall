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
@Table(name = "banner", schema = "marketing")
public class Banner extends BaseEntity {

    @Id
    private UUID id;

    @Column(nullable = false)
    private String title;

    @Column(name = "image_url", nullable = false)
    private String imageUrl;

    @Column(name = "link_type", nullable = false)
    private String linkType;

    @Column(name = "link_value")
    private String linkValue;

    @Column(nullable = false)
    private int sort;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private MarketingStatus status;

    @Column(name = "starts_at")
    private Instant startsAt;

    @Column(name = "ends_at")
    private Instant endsAt;

    protected Banner() {
    }

    public static Banner create(String title, String imageUrl, String linkType, String linkValue,
                                int sort, Instant startsAt, Instant endsAt) {
        Banner banner = new Banner();
        banner.id = UUID.randomUUID();
        banner.title = title;
        banner.imageUrl = imageUrl;
        banner.linkType = linkType;
        banner.linkValue = linkValue;
        banner.sort = sort;
        banner.status = MarketingStatus.ACTIVE;
        banner.startsAt = startsAt;
        banner.endsAt = endsAt;
        return banner;
    }

    public UUID getId() {
        return id;
    }

    public String getTitle() {
        return title;
    }

    public String getImageUrl() {
        return imageUrl;
    }

    public String getLinkType() {
        return linkType;
    }

    public String getLinkValue() {
        return linkValue;
    }

    public int getSort() {
        return sort;
    }

    public MarketingStatus getStatus() {
        return status;
    }

    public Instant getStartsAt() {
        return startsAt;
    }

    public Instant getEndsAt() {
        return endsAt;
    }
}
