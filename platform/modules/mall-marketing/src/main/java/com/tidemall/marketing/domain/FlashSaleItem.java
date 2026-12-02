package com.tidemall.marketing.domain;

import com.tidemall.common.persistence.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.util.UUID;

@Entity
@Table(name = "flash_sale_item", schema = "marketing")
public class FlashSaleItem extends BaseEntity {

    @Id
    private UUID id;

    @Column(name = "sale_id", nullable = false, updatable = false)
    private UUID saleId;

    @Column(name = "spu_id", nullable = false, updatable = false)
    private UUID spuId;

    @Column(name = "sku_id", nullable = false, updatable = false)
    private UUID skuId;

    @Column(name = "sale_price_minor", nullable = false, updatable = false)
    private long salePriceMinor;

    @Column(name = "original_price_minor")
    private Long originalPriceMinor;

    @Column(nullable = false)
    private int stock;

    @Column(nullable = false)
    private int sold;

    @Column(nullable = false)
    private int sort;

    protected FlashSaleItem() {
    }

    public static FlashSaleItem create(UUID saleId, UUID spuId, UUID skuId, long salePriceMinor,
                                       Long originalPriceMinor, int stock, int sort) {
        FlashSaleItem item = new FlashSaleItem();
        item.id = UUID.randomUUID();
        item.saleId = saleId;
        item.spuId = spuId;
        item.skuId = skuId;
        item.salePriceMinor = salePriceMinor;
        item.originalPriceMinor = originalPriceMinor;
        item.stock = stock;
        item.sold = 0;
        item.sort = sort;
        return item;
    }

    public UUID getId() {
        return id;
    }

    public UUID getSaleId() {
        return saleId;
    }

    public UUID getSpuId() {
        return spuId;
    }

    public UUID getSkuId() {
        return skuId;
    }

    public long getSalePriceMinor() {
        return salePriceMinor;
    }

    public Long getOriginalPriceMinor() {
        return originalPriceMinor;
    }

    public int getStock() {
        return stock;
    }

    public int getSold() {
        return sold;
    }

    public int getSort() {
        return sort;
    }
}
