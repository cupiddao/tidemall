package com.tidemall.merchant.domain;

import com.tidemall.common.core.BizException;
import com.tidemall.common.core.CommonErrorCode;
import com.tidemall.common.persistence.BaseEntity;
import com.tidemall.merchant.api.MerchantErrorCode;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.Instant;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

@Entity
@Table(name = "merchant", schema = "merchant")
public class Merchant extends BaseEntity {

    @Id
    private UUID id;

    @Column(name = "owner_user_id", nullable = false, updatable = false)
    private UUID ownerUserId;

    @Column(nullable = false)
    private String name;

    @Column(nullable = false, unique = true)
    private String slug;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private MerchantType type;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private MerchantStatus status;

    @Column(name = "commission_bps", nullable = false)
    private int commissionBps;

    @Column(name = "payout_address", nullable = false, unique = true)
    private String payoutAddress;

    @Column(name = "contact_name")
    private String contactName;

    @Column(name = "contact_phone")
    private String contactPhone;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(nullable = false, columnDefinition = "jsonb")
    private Map<String, Object> kyc = new HashMap<>();

    @Column(name = "review_note")
    private String reviewNote;

    @Column(name = "reviewed_by")
    private UUID reviewedBy;

    @Column(name = "reviewed_at")
    private Instant reviewedAt;

    @Version
    @Column(nullable = false)
    private long version;

    protected Merchant() {
    }

    private Merchant(UUID ownerUserId, String name, String slug, MerchantType type,
                     String payoutAddress, String contactName, String contactPhone,
                     Map<String, Object> kyc) {
        this.id = UUID.randomUUID();
        this.ownerUserId = ownerUserId;
        this.status = MerchantStatus.PENDING;
        this.commissionBps = 500;
        applyProfile(name, slug, type, payoutAddress, contactName, contactPhone, kyc);
    }

    public static Merchant apply(UUID ownerUserId, String name, String slug, MerchantType type,
                                 String payoutAddress, String contactName, String contactPhone,
                                 Map<String, Object> kyc) {
        return new Merchant(ownerUserId, name, slug, type, payoutAddress, contactName, contactPhone, kyc);
    }

    public void reapply(String name, String slug, MerchantType type, String payoutAddress,
                        String contactName, String contactPhone, Map<String, Object> kyc) {
        if (status != MerchantStatus.REJECTED) {
            throw new BizException(MerchantErrorCode.MERCHANT_STATUS_INVALID,
                    "only rejected applications can be resubmitted");
        }
        applyProfile(name, slug, type, payoutAddress, contactName, contactPhone, kyc);
        this.status = MerchantStatus.PENDING;
        clearReview();
    }

    public void approve(UUID reviewerId) {
        requireStatus(MerchantStatus.PENDING, "only pending applications can be approved");
        this.status = MerchantStatus.ACTIVE;
        this.reviewedBy = reviewerId;
        this.reviewedAt = Instant.now();
        this.reviewNote = null;
    }

    public void reject(UUID reviewerId, String reason) {
        requireStatus(MerchantStatus.PENDING, "only pending applications can be rejected");
        this.status = MerchantStatus.REJECTED;
        this.reviewedBy = reviewerId;
        this.reviewedAt = Instant.now();
        this.reviewNote = reason;
    }

    public void suspend(UUID reviewerId, String reason) {
        requireStatus(MerchantStatus.ACTIVE, "only active merchants can be suspended");
        this.status = MerchantStatus.SUSPENDED;
        this.reviewedBy = reviewerId;
        this.reviewedAt = Instant.now();
        this.reviewNote = reason;
    }

    public void resume(UUID reviewerId) {
        requireStatus(MerchantStatus.SUSPENDED, "only suspended merchants can be resumed");
        this.status = MerchantStatus.ACTIVE;
        this.reviewedBy = reviewerId;
        this.reviewedAt = Instant.now();
        this.reviewNote = null;
    }

    public void updateCommission(int commissionBps) {
        this.commissionBps = commissionBps;
    }

    /**
     * Controlled payout address rotation.
     *
     * <p>Only ACTIVE merchants may rotate, the new address must be a lowercase
     * 0x-prefixed 40-hex value and must actually differ from the current one.
     * Uniqueness across merchants is enforced by the caller in the same
     * transaction plus the database unique index on merchant.payout_address.</p>
     */
    public void changePayoutAddress(String newAddress) {
        if (status != MerchantStatus.ACTIVE) {
            throw new BizException(MerchantErrorCode.MERCHANT_INACTIVE,
                    "only active merchants can change the payout address");
        }
        PayoutAddress next = PayoutAddress.of(newAddress);
        if (next.value().equals(this.payoutAddress)) {
            throw new BizException(CommonErrorCode.VALIDATION_FAILED,
                    "new payout address must differ from the current address");
        }
        this.payoutAddress = next.value();
    }

    private void applyProfile(String name, String slug, MerchantType type, String payoutAddress,
                              String contactName, String contactPhone, Map<String, Object> kyc) {
        this.name = name;
        this.slug = slug;
        this.type = type;
        this.payoutAddress = payoutAddress;
        this.contactName = contactName;
        this.contactPhone = contactPhone;
        this.kyc = kyc == null ? new HashMap<>() : new HashMap<>(kyc);
    }

    private void clearReview() {
        this.reviewedBy = null;
        this.reviewedAt = null;
        this.reviewNote = null;
    }

    private void requireStatus(MerchantStatus expected, String message) {
        if (status != expected) {
            throw new BizException(MerchantErrorCode.MERCHANT_STATUS_INVALID, message);
        }
    }

    public UUID getId() {
        return id;
    }

    public UUID getOwnerUserId() {
        return ownerUserId;
    }

    public String getName() {
        return name;
    }

    public String getSlug() {
        return slug;
    }

    public MerchantType getType() {
        return type;
    }

    public MerchantStatus getStatus() {
        return status;
    }

    public int getCommissionBps() {
        return commissionBps;
    }

    public String getPayoutAddress() {
        return payoutAddress;
    }

    public String getContactName() {
        return contactName;
    }

    public String getContactPhone() {
        return contactPhone;
    }

    public Map<String, Object> getKyc() {
        return java.util.Collections.unmodifiableMap(new HashMap<>(kyc));
    }

    public String getReviewNote() {
        return reviewNote;
    }

    public UUID getReviewedBy() {
        return reviewedBy;
    }

    public Instant getReviewedAt() {
        return reviewedAt;
    }
}
