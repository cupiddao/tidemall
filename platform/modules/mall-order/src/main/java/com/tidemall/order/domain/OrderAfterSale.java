package com.tidemall.order.domain;

import com.tidemall.common.core.BizException;
import com.tidemall.common.persistence.BaseEntity;
import com.tidemall.order.api.OrderErrorCode;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "order_aftersale", schema = "orders")
public class OrderAfterSale extends BaseEntity {

    public static final String STATUS_REQUESTED = "REQUESTED";
    public static final String STATUS_APPROVED = "APPROVED";
    public static final String STATUS_REJECTED = "REJECTED";
    public static final String STATUS_CLOSED = "CLOSED";

    @Id
    private UUID id;

    @Column(name = "aftersale_no", nullable = false, unique = true)
    private String aftersaleNo;

    @Column(name = "order_id", nullable = false, unique = true)
    private UUID orderId;

    @Column(name = "buyer_id", nullable = false)
    private UUID buyerId;

    @Column(nullable = false)
    private String reason;

    @Column(nullable = false)
    private String status;

    @Column(name = "decided_by")
    private UUID decidedBy;

    @Column(name = "decision_note")
    private String decisionNote;

    @Column(name = "decided_at")
    private Instant decidedAt;

    protected OrderAfterSale() {
    }

    private OrderAfterSale(String aftersaleNo, UUID orderId, UUID buyerId, String reason) {
        this.id = UUID.randomUUID();
        this.aftersaleNo = aftersaleNo;
        this.orderId = orderId;
        this.buyerId = buyerId;
        this.reason = reason;
        this.status = STATUS_REQUESTED;
    }

    public static OrderAfterSale request(String aftersaleNo, UUID orderId, UUID buyerId, String reason) {
        return new OrderAfterSale(aftersaleNo, orderId, buyerId, reason);
    }

    public void approve(UUID reviewerId, String note) {
        decide(STATUS_APPROVED, reviewerId, note);
    }

    public void reject(UUID reviewerId, String note) {
        decide(STATUS_REJECTED, reviewerId, note);
    }

    private void decide(String target, UUID reviewerId, String note) {
        if (!STATUS_REQUESTED.equals(status)) {
            throw new BizException(OrderErrorCode.ORDER_AFTERSALE_STATE_INVALID,
                    "after-sale already decided");
        }
        this.status = target;
        this.decidedBy = reviewerId;
        this.decisionNote = note;
        this.decidedAt = Instant.now();
    }

    public UUID getId() {
        return id;
    }

    public String getAftersaleNo() {
        return aftersaleNo;
    }

    public UUID getOrderId() {
        return orderId;
    }

    public UUID getBuyerId() {
        return buyerId;
    }

    public String getReason() {
        return reason;
    }

    public String getStatus() {
        return status;
    }

    public UUID getDecidedBy() {
        return decidedBy;
    }

    public String getDecisionNote() {
        return decisionNote;
    }

    public Instant getDecidedAt() {
        return decidedAt;
    }
}
