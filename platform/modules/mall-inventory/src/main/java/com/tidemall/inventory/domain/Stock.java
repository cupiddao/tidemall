package com.tidemall.inventory.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;
import jakarta.persistence.Version;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "stock", schema = "inventory")
public class Stock {

    @Id
    @Column(name = "sku_id")
    private UUID skuId;

    @Column(nullable = false)
    private int available;

    @Column(nullable = false)
    private int reserved;

    @Version
    @Column(nullable = false)
    private long version;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected Stock() {
    }

    private Stock(UUID skuId, int available) {
        this.skuId = skuId;
        this.available = available;
        this.reserved = 0;
        this.updatedAt = Instant.now();
    }

    public static Stock initialize(UUID skuId, int available) {
        return new Stock(skuId, available);
    }

    @PreUpdate
    void touch() {
        this.updatedAt = Instant.now();
    }

    public UUID getSkuId() {
        return skuId;
    }

    public int getAvailable() {
        return available;
    }

    public int getReserved() {
        return reserved;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }
}
