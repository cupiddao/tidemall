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
@Table(name = "product", schema = "points")
public class PointsProduct extends BaseEntity {

    @Id
    private UUID id;

    @Column(nullable = false)
    private String title;

    private String subtitle;

    @Column(name = "cover_url", nullable = false)
    private String coverUrl;

    @Column(name = "points_price", nullable = false)
    private long pointsPrice;

    @Column(nullable = false)
    private int stock;

    @Column(nullable = false)
    private int exchanged;

    @Column(name = "per_user_limit", nullable = false)
    private int perUserLimit;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private PointsProductStatus status;

    @Column(nullable = false)
    private int sort;

    protected PointsProduct() {
    }

    public static PointsProduct create(String title, String subtitle, String coverUrl, long pointsPrice,
                                       int stock, int perUserLimit, int sort) {
        if (pointsPrice <= 0) {
            throw new IllegalArgumentException("pointsPrice must be positive");
        }
        if (stock < 0) {
            throw new IllegalArgumentException("stock must not be negative");
        }
        if (perUserLimit <= 0) {
            throw new IllegalArgumentException("perUserLimit must be positive");
        }
        PointsProduct product = new PointsProduct();
        product.id = UUID.randomUUID();
        product.title = title;
        product.subtitle = subtitle;
        product.coverUrl = coverUrl;
        product.pointsPrice = pointsPrice;
        product.stock = stock;
        product.exchanged = 0;
        product.perUserLimit = perUserLimit;
        product.status = PointsProductStatus.ACTIVE;
        product.sort = sort;
        return product;
    }

    public boolean isActive() {
        return status == PointsProductStatus.ACTIVE;
    }

    public boolean hasStock() {
        return exchanged < stock;
    }

    public void exchange(int quantity) {
        if (quantity <= 0) {
            throw new IllegalArgumentException("quantity must be positive");
        }
        if (exchanged + quantity > stock) {
            throw new IllegalStateException("points product sold out");
        }
        this.exchanged += quantity;
    }

    public void changeStatus(PointsProductStatus status) {
        this.status = status;
    }

    public UUID getId() {
        return id;
    }

    public String getTitle() {
        return title;
    }

    public String getSubtitle() {
        return subtitle;
    }

    public String getCoverUrl() {
        return coverUrl;
    }

    public long getPointsPrice() {
        return pointsPrice;
    }

    public int getStock() {
        return stock;
    }

    public int getExchanged() {
        return exchanged;
    }

    public int getPerUserLimit() {
        return perUserLimit;
    }

    public PointsProductStatus getStatus() {
        return status;
    }

    public int getSort() {
        return sort;
    }
}
