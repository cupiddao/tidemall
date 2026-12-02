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
import jakarta.persistence.Version;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

@Entity
@Table(name = "spu", schema = "catalog")
public class Spu extends BaseEntity {

    @Id
    private UUID id;

    @Column(name = "merchant_id", nullable = false, updatable = false)
    private UUID merchantId;

    @Column(name = "category_id", nullable = false)
    private UUID categoryId;

    @Column(nullable = false)
    private String title;

    private String subtitle;

    private String description;

    @Column(name = "cover_url")
    private String coverUrl;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private SpuStatus status;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(nullable = false, columnDefinition = "jsonb")
    private Map<String, Object> attrs = new HashMap<>();

    @Column(name = "reject_reason")
    private String rejectReason;

    @Version
    @Column(nullable = false)
    private long version;

    protected Spu() {
    }

    public static Spu draft(UUID merchantId, UUID categoryId, String title, String subtitle,
                            String description, String coverUrl, Map<String, Object> attrs) {
        Spu spu = new Spu();
        spu.id = UUID.randomUUID();
        spu.merchantId = merchantId;
        spu.categoryId = categoryId;
        spu.title = title;
        spu.subtitle = subtitle;
        spu.description = description;
        spu.coverUrl = coverUrl;
        spu.attrs = attrs == null ? new HashMap<>() : new HashMap<>(attrs);
        spu.status = SpuStatus.DRAFT;
        return spu;
    }

    public void update(UUID categoryId, String title, String subtitle, String description,
                       String coverUrl, Map<String, Object> attrs) {
        requireEditable();
        if (categoryId != null) {
            this.categoryId = categoryId;
        }
        if (title != null) {
            this.title = title;
        }
        if (subtitle != null) {
            this.subtitle = subtitle;
        }
        if (description != null) {
            this.description = description;
        }
        if (coverUrl != null) {
            this.coverUrl = coverUrl;
        }
        if (attrs != null) {
            this.attrs = new HashMap<>(attrs);
        }
    }

    public void submitForReview() {
        if (status != SpuStatus.DRAFT && status != SpuStatus.REJECTED && status != SpuStatus.OFF_SALE) {
            throw new BizException(CatalogErrorCode.SPU_ILLEGAL_STATE,
                    "only draft, rejected or off-sale products can be submitted");
        }
        this.status = SpuStatus.PENDING;
        this.rejectReason = null;
    }

    public void approve() {
        requireStatus(SpuStatus.PENDING, "only pending products can be approved");
        this.status = SpuStatus.ON_SALE;
        this.rejectReason = null;
    }

    public void reject(String reason) {
        requireStatus(SpuStatus.PENDING, "only pending products can be rejected");
        this.status = SpuStatus.REJECTED;
        this.rejectReason = reason;
    }

    public void takeOffSale() {
        requireStatus(SpuStatus.ON_SALE, "only on-sale products can be taken off sale");
        this.status = SpuStatus.OFF_SALE;
    }

    public void requireEditable() {
        if (status != SpuStatus.DRAFT && status != SpuStatus.REJECTED && status != SpuStatus.OFF_SALE) {
            throw new BizException(CatalogErrorCode.SPU_NOT_EDITABLE,
                    "product can only be edited in draft, rejected or off-sale state");
        }
    }

    private void requireStatus(SpuStatus expected, String message) {
        if (status != expected) {
            throw new BizException(CatalogErrorCode.SPU_ILLEGAL_STATE, message);
        }
    }

    public UUID getId() {
        return id;
    }

    public UUID getMerchantId() {
        return merchantId;
    }

    public UUID getCategoryId() {
        return categoryId;
    }

    public String getTitle() {
        return title;
    }

    public String getSubtitle() {
        return subtitle;
    }

    public String getDescription() {
        return description;
    }

    public String getCoverUrl() {
        return coverUrl;
    }

    public SpuStatus getStatus() {
        return status;
    }

    public Map<String, Object> getAttrs() {
        return java.util.Collections.unmodifiableMap(new HashMap<>(attrs));
    }

    public String getRejectReason() {
        return rejectReason;
    }
}
