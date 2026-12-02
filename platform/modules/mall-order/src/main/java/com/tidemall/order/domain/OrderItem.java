package com.tidemall.order.domain;

import com.tidemall.common.persistence.BaseEntity;
import com.tidemall.pricing.api.PricingApi;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.util.Collections;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

@Entity
@Table(name = "order_item", schema = "orders")
public class OrderItem extends BaseEntity {

    @Id
    private UUID id;

    @Column(name = "order_id", nullable = false, updatable = false)
    private UUID orderId;

    @Column(name = "spu_id", nullable = false)
    private UUID spuId;

    @Column(name = "sku_id", nullable = false)
    private UUID skuId;

    @Column(name = "spu_title", nullable = false)
    private String spuTitle;

    @Column(name = "sku_title", nullable = false)
    private String skuTitle;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "sku_attrs", nullable = false, columnDefinition = "jsonb")
    private Map<String, Object> skuAttrs = new HashMap<>();

    @Column(name = "image_url")
    private String imageUrl;

    @Column(name = "unit_price_minor", nullable = false)
    private long unitPriceMinor;

    @Column(nullable = false)
    private int qty;

    @Column(name = "amount_minor", nullable = false)
    private long amountMinor;

    @Column(name = "commission_bps", nullable = false)
    private int commissionBps;

    @Column(name = "commission_minor", nullable = false)
    private long commissionMinor;

    protected OrderItem() {
    }

    private OrderItem(UUID orderId, PricingApi.QuoteItem quoteItem) {
        this.id = UUID.randomUUID();
        this.orderId = orderId;
        this.spuId = quoteItem.spuId();
        this.skuId = quoteItem.skuId();
        this.spuTitle = quoteItem.spuTitle();
        this.skuTitle = quoteItem.skuTitle();
        this.skuAttrs = quoteItem.skuAttrs() == null ? new HashMap<>() : new HashMap<>(quoteItem.skuAttrs());
        this.imageUrl = quoteItem.imageUrl();
        this.unitPriceMinor = quoteItem.unitPriceMinor();
        this.qty = quoteItem.qty();
        this.amountMinor = quoteItem.amountMinor();
        this.commissionBps = quoteItem.commissionBps();
        this.commissionMinor = quoteItem.commissionMinor();
    }

    public static OrderItem fromQuote(UUID orderId, PricingApi.QuoteItem quoteItem) {
        return new OrderItem(orderId, quoteItem);
    }

    public UUID getId() {
        return id;
    }

    public UUID getOrderId() {
        return orderId;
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

    public Map<String, Object> getSkuAttrs() {
        return Collections.unmodifiableMap(new HashMap<>(skuAttrs));
    }

    public String getImageUrl() {
        return imageUrl;
    }

    public long getUnitPriceMinor() {
        return unitPriceMinor;
    }

    public int getQty() {
        return qty;
    }

    public long getAmountMinor() {
        return amountMinor;
    }

    public int getCommissionBps() {
        return commissionBps;
    }

    public long getCommissionMinor() {
        return commissionMinor;
    }
}
