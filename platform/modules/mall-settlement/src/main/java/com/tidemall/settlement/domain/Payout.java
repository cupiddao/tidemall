package com.tidemall.settlement.domain;

import com.tidemall.common.core.BizException;
import com.tidemall.common.persistence.BaseEntity;
import com.tidemall.settlement.api.SettlementErrorCode;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "payout", schema = "settlement")
public class Payout extends BaseEntity {

    @Id
    private UUID id;

    @Column(name = "payout_no", nullable = false, unique = true, updatable = false)
    private String payoutNo;

    @Column(name = "merchant_id", nullable = false, updatable = false)
    private UUID merchantId;

    @Column(name = "payout_address", nullable = false, updatable = false)
    private String payoutAddress;

    @Column(name = "amount_minor", nullable = false, updatable = false)
    private long amountMinor;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private PayoutStatus status;

    @Column(name = "chain_id")
    private Long chainId;

    @Column(name = "tx_hash")
    private String txHash;

    @Column(name = "submitted_at")
    private Instant submittedAt;

    @Column(name = "confirmed_at")
    private Instant confirmedAt;

    @Version
    @Column(nullable = false)
    private long version;

    protected Payout() {
    }

    private Payout(String payoutNo, UUID merchantId, String payoutAddress, long amountMinor) {
        this.id = UUID.randomUUID();
        this.payoutNo = payoutNo;
        this.merchantId = merchantId;
        this.payoutAddress = payoutAddress;
        this.amountMinor = amountMinor;
        this.status = PayoutStatus.REQUESTED;
    }

    public static Payout request(String payoutNo, UUID merchantId, String payoutAddress, long amountMinor) {
        return new Payout(payoutNo, merchantId, payoutAddress, amountMinor);
    }

    public void submit(String txHash) {
        requireActive();
        this.txHash = txHash;
        this.status = PayoutStatus.SUBMITTED;
        this.submittedAt = Instant.now();
    }

    public void confirm(long chainId, String txHash) {
        if (status == PayoutStatus.CONFIRMED) {
            return;
        }
        if (status == PayoutStatus.CANCELLED) {
            throw new BizException(SettlementErrorCode.SETTLEMENT_PAYOUT_STATE_INVALID,
                    "payout is cancelled");
        }
        this.chainId = chainId;
        this.txHash = txHash;
        this.status = PayoutStatus.CONFIRMED;
        this.confirmedAt = Instant.now();
    }

    public void cancel() {
        if (status == PayoutStatus.CANCELLED) {
            return;
        }
        if (status != PayoutStatus.REQUESTED && status != PayoutStatus.SUBMITTED) {
            throw new BizException(SettlementErrorCode.SETTLEMENT_PAYOUT_STATE_INVALID,
                    "only requested or submitted payouts can be cancelled");
        }
        this.status = PayoutStatus.CANCELLED;
    }

    private void requireActive() {
        if (status != PayoutStatus.REQUESTED && status != PayoutStatus.SUBMITTED) {
            throw new BizException(SettlementErrorCode.SETTLEMENT_PAYOUT_STATE_INVALID,
                    "payout is not active");
        }
    }

    public UUID getId() {
        return id;
    }

    public String getPayoutNo() {
        return payoutNo;
    }

    public UUID getMerchantId() {
        return merchantId;
    }

    public String getPayoutAddress() {
        return payoutAddress;
    }

    public long getAmountMinor() {
        return amountMinor;
    }

    public PayoutStatus getStatus() {
        return status;
    }

    public Long getChainId() {
        return chainId;
    }

    public String getTxHash() {
        return txHash;
    }

    public Instant getSubmittedAt() {
        return submittedAt;
    }

    public Instant getConfirmedAt() {
        return confirmedAt;
    }
}
