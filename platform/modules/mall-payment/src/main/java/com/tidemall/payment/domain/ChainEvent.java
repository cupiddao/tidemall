package com.tidemall.payment.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.Instant;
import java.util.Collections;
import java.util.HashMap;
import java.util.Map;

@Entity
@Table(name = "chain_event", schema = "payment")
public class ChainEvent {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "chain_id", nullable = false)
    private long chainId;

    @Column(name = "block_number", nullable = false)
    private long blockNumber;

    @Column(name = "block_hash", nullable = false)
    private String blockHash;

    @Column(name = "tx_hash", nullable = false)
    private String txHash;

    @Column(name = "log_index", nullable = false)
    private int logIndex;

    @Column(name = "contract_address", nullable = false)
    private String contractAddress;

    @Column(name = "event_type", nullable = false)
    private String eventType;

    @Column(name = "order_key")
    private byte[] orderKey;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(nullable = false, columnDefinition = "jsonb")
    private Map<String, Object> payload = new HashMap<>();

    @Column(nullable = false)
    private int confirmations;

    @Column(name = "processed_at")
    private Instant processedAt;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    protected ChainEvent() {
    }

    private ChainEvent(long chainId, long blockNumber, String blockHash, String txHash, int logIndex,
                       String contractAddress, String eventType, byte[] orderKey, Map<String, Object> payload,
                       int confirmations) {
        this.chainId = chainId;
        this.blockNumber = blockNumber;
        this.blockHash = blockHash;
        this.txHash = txHash;
        this.logIndex = logIndex;
        this.contractAddress = contractAddress;
        this.eventType = eventType;
        this.orderKey = orderKey;
        this.payload = payload == null ? new HashMap<>() : new HashMap<>(payload);
        this.confirmations = confirmations;
        this.createdAt = Instant.now();
    }

    public static ChainEvent create(long chainId, long blockNumber, String blockHash, String txHash, int logIndex,
                                    String contractAddress, String eventType, byte[] orderKey,
                                    Map<String, Object> payload, int confirmations) {
        return new ChainEvent(chainId, blockNumber, blockHash, txHash, logIndex, contractAddress, eventType,
                orderKey, payload, confirmations);
    }

    public void updateConfirmations(int confirmations) {
        this.confirmations = Math.max(this.confirmations, confirmations);
    }

    public void markProcessed() {
        this.processedAt = Instant.now();
    }

    /**
     * True once the side effects (order transition, ledger entries) for this log
     * have been applied. Replayed logs must not be applied a second time.
     */
    public boolean isProcessed() {
        return this.processedAt != null;
    }

    public Long getId() {
        return id;
    }

    public long getChainId() {
        return chainId;
    }

    public long getBlockNumber() {
        return blockNumber;
    }

    public String getBlockHash() {
        return blockHash;
    }

    public String getTxHash() {
        return txHash;
    }

    public int getLogIndex() {
        return logIndex;
    }

    public String getContractAddress() {
        return contractAddress;
    }

    public String getEventType() {
        return eventType;
    }

    public byte[] getOrderKey() {
        return orderKey == null ? null : orderKey.clone();
    }

    public Map<String, Object> getPayload() {
        return Collections.unmodifiableMap(new HashMap<>(payload));
    }

    public int getConfirmations() {
        return confirmations;
    }

    public Instant getProcessedAt() {
        return processedAt;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }
}
