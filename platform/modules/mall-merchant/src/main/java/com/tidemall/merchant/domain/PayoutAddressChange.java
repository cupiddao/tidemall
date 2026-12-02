package com.tidemall.merchant.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;

import java.time.Instant;
import java.util.UUID;

/**
 * Append-only audit trail for payout address rotations.
 *
 * <p>Kept in the merchant schema (no cross-module foreign keys) so the merchant
 * service can prove who changed the withdrawal destination and when.</p>
 */
@Entity
@Table(name = "payout_address_change", schema = "merchant")
public class PayoutAddressChange {

    @Id
    private UUID id;

    @Column(name = "merchant_id", nullable = false, updatable = false)
    private UUID merchantId;

    @Column(name = "old_address", nullable = false, updatable = false)
    private String oldAddress;

    @Column(name = "new_address", nullable = false, updatable = false)
    private String newAddress;

    @Column(name = "changed_by", nullable = false, updatable = false)
    private UUID changedBy;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    protected PayoutAddressChange() {
    }

    private PayoutAddressChange(UUID merchantId, String oldAddress, String newAddress, UUID changedBy) {
        this.id = UUID.randomUUID();
        this.merchantId = merchantId;
        this.oldAddress = oldAddress;
        this.newAddress = newAddress;
        this.changedBy = changedBy;
    }

    public static PayoutAddressChange record(UUID merchantId, String oldAddress, String newAddress,
                                             UUID changedBy) {
        return new PayoutAddressChange(merchantId, oldAddress, newAddress, changedBy);
    }

    @PrePersist
    void onCreate() {
        if (createdAt == null) {
            createdAt = Instant.now();
        }
    }

    public UUID getId() {
        return id;
    }

    public UUID getMerchantId() {
        return merchantId;
    }

    public String getOldAddress() {
        return oldAddress;
    }

    public String getNewAddress() {
        return newAddress;
    }

    public UUID getChangedBy() {
        return changedBy;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }
}
