package com.tidemall.points.domain;

import com.tidemall.common.persistence.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.util.UUID;

@Entity
@Table(name = "catalog_redemption", schema = "points")
public class PointsCatalogRedemption extends BaseEntity {

    @Id
    private UUID id;

    @Column(name = "user_id", nullable = false)
    private UUID userId;

    @Column(name = "spu_id", nullable = false)
    private UUID spuId;

    @Column(name = "sku_id", nullable = false)
    private UUID skuId;

    @Column(name = "spu_title", nullable = false)
    private String spuTitle;

    @Column(name = "sku_title", nullable = false)
    private String skuTitle;

    @Column(name = "cover_url")
    private String coverUrl;

    @Column(name = "unit_price_minor", nullable = false)
    private long unitPriceMinor;

    @Column(name = "points_cost", nullable = false)
    private long pointsCost;

    @Column(nullable = false)
    private int quantity;

    @Column(nullable = false)
    private String status;

    protected PointsCatalogRedemption() {
    }

    public static PointsCatalogRedemption complete(UUID userId, UUID spuId, UUID skuId, String spuTitle,
                                                   String skuTitle, String coverUrl, long unitPriceMinor,
                                                   long pointsCost, int quantity) {
        PointsCatalogRedemption redemption = new PointsCatalogRedemption();
        redemption.id = UUID.randomUUID();
        redemption.userId = userId;
        redemption.spuId = spuId;
        redemption.skuId = skuId;
        redemption.spuTitle = spuTitle;
        redemption.skuTitle = skuTitle;
        redemption.coverUrl = coverUrl;
        redemption.unitPriceMinor = unitPriceMinor;
        redemption.pointsCost = pointsCost;
        redemption.quantity = quantity;
        redemption.status = "COMPLETED";
        return redemption;
    }

    public UUID getId() {
        return id;
    }

    public UUID getUserId() {
        return userId;
    }

    public UUID getSpuId() {
        return spuId;
    }

    public UUID getSkuId() {
        return skuId;
    }

    public String getSpuTitle() {
        return spuTitle;
    }

    public String getSkuTitle() {
        return skuTitle;
    }

    public String getCoverUrl() {
        return coverUrl;
    }

    public long getUnitPriceMinor() {
        return unitPriceMinor;
    }

    public long getPointsCost() {
        return pointsCost;
    }

    public int getQuantity() {
        return quantity;
    }

    public String getStatus() {
        return status;
    }
}
