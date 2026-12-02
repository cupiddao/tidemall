package com.tidemall.catalog.domain;

import com.tidemall.catalog.api.CatalogErrorCode;
import com.tidemall.common.core.BizException;
import com.tidemall.common.persistence.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

@Entity
@Table(name = "sku", schema = "catalog")
public class Sku extends BaseEntity {

    @Id
    private UUID id;

    @Column(name = "spu_id", nullable = false, updatable = false)
    private UUID spuId;

    @Column(name = "sku_code", nullable = false)
    private String skuCode;

    @Column(nullable = false)
    private String title;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(nullable = false, columnDefinition = "jsonb")
    private Map<String, Object> attrs = new HashMap<>();

    @Column(name = "image_url")
    private String imageUrl;

    @Column(name = "price_minor", nullable = false)
    private long priceMinor;

    @Column(name = "original_price_minor")
    private Long originalPriceMinor;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private SkuStatus status;

    protected Sku() {
    }

    public static Sku create(UUID spuId, String skuCode, String title, Map<String, Object> attrs,
                             String imageUrl, long priceMinor, Long originalPriceMinor) {
        validatePrice(priceMinor, originalPriceMinor);
        Sku sku = new Sku();
        sku.id = UUID.randomUUID();
        sku.spuId = spuId;
        sku.skuCode = skuCode;
        sku.title = title;
        sku.attrs = attrs == null ? new HashMap<>() : new HashMap<>(attrs);
        sku.imageUrl = imageUrl;
        sku.priceMinor = priceMinor;
        sku.originalPriceMinor = originalPriceMinor;
        sku.status = SkuStatus.ACTIVE;
        return sku;
    }

    public void update(String skuCode, String title, Map<String, Object> attrs, String imageUrl,
                       long priceMinor, Long originalPriceMinor) {
        validatePrice(priceMinor, originalPriceMinor);
        this.skuCode = skuCode;
        this.title = title;
        this.attrs = attrs == null ? new HashMap<>() : new HashMap<>(attrs);
        if (imageUrl != null) {
            this.imageUrl = imageUrl;
        }
        this.priceMinor = priceMinor;
        this.originalPriceMinor = originalPriceMinor;
        this.status = SkuStatus.ACTIVE;
    }

    public void disable() {
        this.status = SkuStatus.DISABLED;
    }

    public boolean isActive() {
        return status == SkuStatus.ACTIVE;
    }

    private static void validatePrice(long priceMinor, Long originalPriceMinor) {
        if (priceMinor <= 0) {
            throw new BizException(CatalogErrorCode.SKU_PRICE_INVALID, "sku price must be positive");
        }
        if (originalPriceMinor != null && originalPriceMinor < priceMinor) {
            throw new BizException(CatalogErrorCode.SKU_PRICE_INVALID,
                    "original price must not be lower than the sale price");
        }
    }

    public UUID getId() {
        return id;
    }

    public UUID getSpuId() {
        return spuId;
    }

    public String getSkuCode() {
        return skuCode;
    }

    public String getTitle() {
        return title;
    }

    public Map<String, Object> getAttrs() {
        return java.util.Collections.unmodifiableMap(new HashMap<>(attrs));
    }

    public String getImageUrl() {
        return imageUrl;
    }

    public long getPriceMinor() {
        return priceMinor;
    }

    public Long getOriginalPriceMinor() {
        return originalPriceMinor;
    }

    public SkuStatus getStatus() {
        return status;
    }
}
