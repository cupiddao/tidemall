package com.tidemall.points.domain;

import com.tidemall.common.persistence.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.util.UUID;

@Entity
@Table(name = "redemption", schema = "points")
public class PointsRedemption extends BaseEntity {

    @Id
    private UUID id;

    @Column(name = "user_id", nullable = false)
    private UUID userId;

    @Column(name = "product_id", nullable = false)
    private UUID productId;

    @Column(name = "product_title", nullable = false)
    private String productTitle;

    @Column(name = "points_cost", nullable = false)
    private long pointsCost;

    @Column(nullable = false)
    private int quantity;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private PointsRedemptionStatus status;

    protected PointsRedemption() {
    }

    public static PointsRedemption complete(UUID userId, PointsProduct product, int quantity) {
        if (quantity <= 0) {
            throw new IllegalArgumentException("quantity must be positive");
        }
        PointsRedemption redemption = new PointsRedemption();
        redemption.id = UUID.randomUUID();
        redemption.userId = userId;
        redemption.productId = product.getId();
        redemption.productTitle = product.getTitle();
        redemption.pointsCost = Math.multiplyExact(product.getPointsPrice(), quantity);
        redemption.quantity = quantity;
        redemption.status = PointsRedemptionStatus.COMPLETED;
        return redemption;
    }

    public UUID getId() {
        return id;
    }

    public UUID getUserId() {
        return userId;
    }

    public UUID getProductId() {
        return productId;
    }

    public String getProductTitle() {
        return productTitle;
    }

    public long getPointsCost() {
        return pointsCost;
    }

    public int getQuantity() {
        return quantity;
    }

    public PointsRedemptionStatus getStatus() {
        return status;
    }
}
