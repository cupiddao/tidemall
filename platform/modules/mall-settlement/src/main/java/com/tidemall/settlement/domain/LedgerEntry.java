package com.tidemall.settlement.domain;

import com.tidemall.common.persistence.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "ledger_entry", schema = "settlement")
public class LedgerEntry extends BaseEntity {

    @Id
    private UUID id;

    @Column(name = "merchant_id", nullable = false, updatable = false)
    private UUID merchantId;

    @Column(name = "order_id", updatable = false)
    private UUID orderId;

    @Enumerated(EnumType.STRING)
    @Column(name = "entry_type", nullable = false, updatable = false)
    private LedgerEntryType entryType;

    @Column(name = "amount_minor", nullable = false, updatable = false)
    private long amountMinor;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private LedgerStatus status;

    @Column(name = "available_at")
    private Instant availableAt;

    protected LedgerEntry() {
    }

    private LedgerEntry(UUID merchantId, UUID orderId, LedgerEntryType entryType,
                        long amountMinor, LedgerStatus status) {
        this.id = UUID.randomUUID();
        this.merchantId = merchantId;
        this.orderId = orderId;
        this.entryType = entryType;
        this.amountMinor = amountMinor;
        this.status = status;
    }

    public static LedgerEntry orderEntry(UUID merchantId, UUID orderId, LedgerEntryType type, long amountMinor) {
        return new LedgerEntry(merchantId, orderId, type, amountMinor, LedgerStatus.PENDING);
    }

    public static LedgerEntry payout(UUID merchantId, long amountMinor) {
        return new LedgerEntry(merchantId, null, LedgerEntryType.PAYOUT, -amountMinor, LedgerStatus.PAID);
    }

    public void release() {
        if (status == LedgerStatus.PENDING) {
            this.status = LedgerStatus.AVAILABLE;
            this.availableAt = Instant.now();
        }
    }

    public void reverse() {
        if (status != LedgerStatus.PAID) {
            this.status = LedgerStatus.REVERSED;
        }
    }

    public UUID getId() {
        return id;
    }

    public UUID getMerchantId() {
        return merchantId;
    }

    public UUID getOrderId() {
        return orderId;
    }

    public LedgerEntryType getEntryType() {
        return entryType;
    }

    public long getAmountMinor() {
        return amountMinor;
    }

    public LedgerStatus getStatus() {
        return status;
    }

    public Instant getAvailableAt() {
        return availableAt;
    }
}
