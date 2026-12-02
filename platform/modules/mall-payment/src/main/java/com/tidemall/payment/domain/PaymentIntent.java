package com.tidemall.payment.domain;

import com.tidemall.common.core.BizException;
import com.tidemall.common.persistence.BaseEntity;
import com.tidemall.payment.api.PaymentErrorCode;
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
@Table(name = "payment_intent", schema = "payment")
public class PaymentIntent extends BaseEntity {

    @Id
    private UUID id;

    @Column(name = "order_id", nullable = false, unique = true, updatable = false)
    private UUID orderId;

    @Column(name = "order_no", nullable = false, updatable = false)
    private String orderNo;

    @Column(name = "order_key", nullable = false, unique = true, updatable = false)
    private byte[] orderKey;

    @Column(name = "chain_id", nullable = false, updatable = false)
    private long chainId;

    @Column(name = "token_address", nullable = false, updatable = false)
    private String tokenAddress;

    @Column(name = "token_decimals", nullable = false, updatable = false)
    private int tokenDecimals;

    @Column(name = "amount_minor", nullable = false, updatable = false)
    private long amountMinor;

    @Column(name = "fee_bps", nullable = false, updatable = false)
    private int feeBps;

    @Column(name = "merchant_address", nullable = false, updatable = false)
    private String merchantAddress;

    @Column(name = "payer_address")
    private String payerAddress;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private PaymentStatus status;

    @Column(name = "tx_hash")
    private String txHash;

    @Column(name = "block_number")
    private Long blockNumber;

    @Column(name = "block_hash")
    private String blockHash;

    @Column(name = "log_index")
    private Integer logIndex;

    @Column(nullable = false)
    private int confirmations;

    @Column(name = "expires_at", nullable = false, updatable = false)
    private Instant expiresAt;

    @Column(name = "confirmed_at")
    private Instant confirmedAt;

    @Column(name = "refund_requested_at")
    private Instant refundRequestedAt;

    @Column(name = "refund_tx_hash")
    private String refundTxHash;

    @Column(name = "refunded_at")
    private Instant refundedAt;

    @Version
    @Column(nullable = false)
    private long version;

    protected PaymentIntent() {
    }

    private PaymentIntent(UUID orderId, String orderNo, byte[] orderKey, long chainId, String tokenAddress,
                          int tokenDecimals, long amountMinor, int feeBps, String merchantAddress,
                          Instant expiresAt) {
        this.id = UUID.randomUUID();
        this.orderId = orderId;
        this.orderNo = orderNo;
        this.orderKey = orderKey;
        this.chainId = chainId;
        this.tokenAddress = tokenAddress;
        this.tokenDecimals = tokenDecimals;
        this.amountMinor = amountMinor;
        this.feeBps = feeBps;
        this.merchantAddress = merchantAddress;
        this.status = PaymentStatus.INITIATED;
        this.confirmations = 0;
        this.expiresAt = expiresAt;
    }

    public static PaymentIntent create(UUID orderId, String orderNo, byte[] orderKey, long chainId,
                                       String tokenAddress, int tokenDecimals, long amountMinor, int feeBps,
                                       String merchantAddress, Instant expiresAt) {
        return new PaymentIntent(orderId, orderNo, orderKey, chainId, tokenAddress, tokenDecimals,
                amountMinor, feeBps, merchantAddress, expiresAt);
    }

    public void observe(String payerAddress, String txHash, long blockNumber, String blockHash,
                        int logIndex, int confirmations) {
        if (status == PaymentStatus.CONFIRMED) {
            return;
        }
        this.payerAddress = payerAddress;
        this.txHash = txHash;
        this.blockNumber = blockNumber;
        this.blockHash = blockHash;
        this.logIndex = logIndex;
        this.confirmations = Math.max(this.confirmations, confirmations);
        this.status = this.confirmations <= 0 ? PaymentStatus.TX_SEEN : PaymentStatus.CONFIRMING;
    }

    public void refreshConfirmations(int confirmations) {
        this.confirmations = Math.max(this.confirmations, confirmations);
        if (status == PaymentStatus.TX_SEEN && this.confirmations > 0) {
            this.status = PaymentStatus.CONFIRMING;
        }
    }

    public void confirm(String payerAddress, int confirmations) {
        if (status == PaymentStatus.CONFIRMED) {
            return;
        }
        this.payerAddress = payerAddress;
        this.confirmations = Math.max(this.confirmations, confirmations);
        this.status = PaymentStatus.CONFIRMED;
        this.confirmedAt = Instant.now();
    }

    public void expire() {
        if (status == PaymentStatus.INITIATED) {
            this.status = PaymentStatus.EXPIRED;
        }
    }

    public void underpaid(String payerAddress, int confirmations) {
        this.payerAddress = payerAddress;
        this.confirmations = Math.max(this.confirmations, confirmations);
        this.status = PaymentStatus.UNDERPAID;
    }

    public void latePayment(String payerAddress, int confirmations) {
        this.payerAddress = payerAddress;
        this.confirmations = Math.max(this.confirmations, confirmations);
        this.status = PaymentStatus.LATE_PAYMENT;
    }

    public void markReorged() {
        this.status = PaymentStatus.REORGED;
    }

    public void requestRefund() {
        if (status == PaymentStatus.REFUND_PENDING || status == PaymentStatus.REFUNDED) {
            return;
        }
        if (status != PaymentStatus.CONFIRMED) {
            throw new BizException(PaymentErrorCode.PAYMENT_NOT_REFUNDABLE,
                    "only confirmed payments can be refunded");
        }
        this.status = PaymentStatus.REFUND_PENDING;
        this.refundRequestedAt = Instant.now();
    }

    /**
     * Terminal transition of the refund leg. Only an intent that has already been
     * moved to {@link PaymentStatus#REFUND_PENDING} (or is already refunded, which
     * makes the call a no-op) may become REFUNDED; every other status is refused so
     * that an unsolicited on-chain event can never shortcut the refund workflow.
     */
    public void markRefunded(String txHash) {
        if (status == PaymentStatus.REFUNDED) {
            return;
        }
        if (status != PaymentStatus.REFUND_PENDING) {
            throw new BizException(PaymentErrorCode.PAYMENT_NOT_REFUNDABLE,
                    "only refund-pending payments can be marked refunded, was " + status);
        }
        if (txHash == null || txHash.isBlank()) {
            throw new BizException(PaymentErrorCode.PAYMENT_EVENT_INVALID,
                    "refund transaction hash is required");
        }
        this.refundTxHash = txHash;
        this.refundedAt = Instant.now();
        this.status = PaymentStatus.REFUNDED;
    }

    public UUID getId() {
        return id;
    }

    public UUID getOrderId() {
        return orderId;
    }

    public String getOrderNo() {
        return orderNo;
    }

    public byte[] getOrderKey() {
        return orderKey == null ? null : orderKey.clone();
    }

    public long getChainId() {
        return chainId;
    }

    public String getTokenAddress() {
        return tokenAddress;
    }

    public int getTokenDecimals() {
        return tokenDecimals;
    }

    public long getAmountMinor() {
        return amountMinor;
    }

    public int getFeeBps() {
        return feeBps;
    }

    public String getMerchantAddress() {
        return merchantAddress;
    }

    public String getPayerAddress() {
        return payerAddress;
    }

    public PaymentStatus getStatus() {
        return status;
    }

    public String getTxHash() {
        return txHash;
    }

    public Long getBlockNumber() {
        return blockNumber;
    }

    public String getBlockHash() {
        return blockHash;
    }

    public Integer getLogIndex() {
        return logIndex;
    }

    public int getConfirmations() {
        return confirmations;
    }

    public Instant getExpiresAt() {
        return expiresAt;
    }

    public Instant getConfirmedAt() {
        return confirmedAt;
    }

    public Instant getRefundRequestedAt() {
        return refundRequestedAt;
    }

    public String getRefundTxHash() {
        return refundTxHash;
    }

    public Instant getRefundedAt() {
        return refundedAt;
    }
}
