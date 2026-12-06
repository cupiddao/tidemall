package com.tidemall.order.domain;

import com.tidemall.common.core.BizException;
import com.tidemall.common.persistence.BaseEntity;
import com.tidemall.order.api.OrderErrorCode;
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
import java.util.Collections;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

@Entity
@Table(name = "orders", schema = "orders")
public class Order extends BaseEntity {

    @Id
    private UUID id;

    @Column(name = "order_no", nullable = false, unique = true, updatable = false)
    private String orderNo;

    @Column(name = "idempotency_key", nullable = false, updatable = false)
    private String idempotencyKey;

    @Column(name = "buyer_id", nullable = false, updatable = false)
    private UUID buyerId;

    @Column(name = "merchant_id", nullable = false, updatable = false)
    private UUID merchantId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private OrderStatus status;

    @Column(nullable = false, length = 8)
    private String currency;

    @Column(name = "subtotal_minor", nullable = false)
    private long subtotalMinor;

    @Column(name = "shipping_minor", nullable = false)
    private long shippingMinor;

    @Column(name = "discount_minor", nullable = false)
    private long discountMinor;

    @Column(name = "total_minor", nullable = false)
    private long totalMinor;

    @Column(name = "commission_minor", nullable = false)
    private long commissionMinor;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "address_snapshot", nullable = false, columnDefinition = "jsonb")
    private Map<String, Object> addressSnapshot = new HashMap<>();

    @Column(name = "buyer_note")
    private String buyerNote;

    @Column(name = "payment_deadline", nullable = false)
    private Instant paymentDeadline;

    @Column(name = "points_cost", nullable = false)
    private long pointsCost;

    @Column(name = "paid_at")
    private Instant paidAt;

    @Column(name = "completed_at")
    private Instant completedAt;

    @Version
    @Column(nullable = false)
    private long version;

    protected Order() {
    }

    private Order(String orderNo, String idempotencyKey, UUID buyerId, UUID merchantId, String currency,
                  long subtotalMinor, long shippingMinor, long discountMinor, long totalMinor,
                  long commissionMinor, Map<String, Object> addressSnapshot, String buyerNote,
                  Instant paymentDeadline) {
        this.id = UUID.randomUUID();
        this.orderNo = orderNo;
        this.idempotencyKey = idempotencyKey;
        this.buyerId = buyerId;
        this.merchantId = merchantId;
        this.status = OrderStatus.AWAITING_PAYMENT;
        this.currency = currency;
        this.subtotalMinor = subtotalMinor;
        this.shippingMinor = shippingMinor;
        this.discountMinor = discountMinor;
        this.totalMinor = totalMinor;
        this.commissionMinor = commissionMinor;
        this.addressSnapshot = addressSnapshot == null ? new HashMap<>() : new HashMap<>(addressSnapshot);
        this.buyerNote = buyerNote;
        this.paymentDeadline = paymentDeadline;
    }

    public static Order create(String orderNo, String idempotencyKey, UUID buyerId, UUID merchantId,
                               String currency, long subtotalMinor, long shippingMinor, long discountMinor,
                               long totalMinor, long commissionMinor, Map<String, Object> addressSnapshot,
                               String buyerNote, Instant paymentDeadline) {
        return new Order(orderNo, idempotencyKey, buyerId, merchantId, currency, subtotalMinor, shippingMinor,
                discountMinor, totalMinor, commissionMinor, addressSnapshot, buyerNote, paymentDeadline);
    }

    /** 积分支付订单：下单即已支付，payment_deadline 仅占位。 */
    public static Order createPaidWithPoints(String orderNo, String idempotencyKey, UUID buyerId,
                                             UUID merchantId, String currency, long subtotalMinor,
                                             long shippingMinor, long discountMinor, long totalMinor,
                                             long commissionMinor, long pointsCost,
                                             Map<String, Object> addressSnapshot, String buyerNote,
                                             Instant now) {
        Order order = new Order(orderNo, idempotencyKey, buyerId, merchantId, currency, subtotalMinor,
                shippingMinor, discountMinor, totalMinor, commissionMinor, addressSnapshot, buyerNote, now);
        order.status = OrderStatus.PAID;
        order.paidAt = now;
        order.pointsCost = pointsCost;
        return order;
    }

    public long getPointsCost() {
        return pointsCost;
    }

    public void transition(OrderStatus target, String actor) {
        if (!status.canTransitionTo(target)) {
            throw new BizException(OrderErrorCode.ORDER_ILLEGAL_STATE,
                    "illegal order transition " + status + " -> " + target);
        }
        this.status = target;
        Instant now = Instant.now();
        if (target == OrderStatus.PAID) {
            this.paidAt = now;
        }
        if (target == OrderStatus.COMPLETED) {
            if (this.completedAt == null) {
                this.completedAt = now;
            }
        }
    }

    public void cancel(String actor) {
        if (status == OrderStatus.CLOSED) {
            return;
        }
        if (status != OrderStatus.AWAITING_PAYMENT) {
            throw new BizException(OrderErrorCode.ORDER_NOT_CANCELLABLE,
                    "only orders awaiting payment can be cancelled");
        }
        transition(OrderStatus.CLOSED, actor);
    }

    public void ship(String actor) {
        if (status == OrderStatus.SHIPPED) {
            return;
        }
        if (status == OrderStatus.PAID) {
            transition(OrderStatus.FULFILLING, actor);
        }
        if (status != OrderStatus.FULFILLING) {
            throw new BizException(OrderErrorCode.ORDER_ILLEGAL_STATE,
                    "only paid orders can be shipped");
        }
        transition(OrderStatus.SHIPPED, actor);
    }

    public void complete(String actor) {
        if (status == OrderStatus.COMPLETED) {
            return;
        }
        if (status != OrderStatus.SHIPPED) {
            throw new BizException(OrderErrorCode.ORDER_ILLEGAL_STATE,
                    "only shipped orders can be completed");
        }
        transition(OrderStatus.COMPLETED, actor);
    }

    public UUID getId() {
        return id;
    }

    public String getOrderNo() {
        return orderNo;
    }

    public String getIdempotencyKey() {
        return idempotencyKey;
    }

    public UUID getBuyerId() {
        return buyerId;
    }

    public UUID getMerchantId() {
        return merchantId;
    }

    public OrderStatus getStatus() {
        return status;
    }

    public String getCurrency() {
        return currency;
    }

    public long getSubtotalMinor() {
        return subtotalMinor;
    }

    public long getShippingMinor() {
        return shippingMinor;
    }

    public long getDiscountMinor() {
        return discountMinor;
    }

    public long getTotalMinor() {
        return totalMinor;
    }

    public long getCommissionMinor() {
        return commissionMinor;
    }

    public Map<String, Object> getAddressSnapshot() {
        return Collections.unmodifiableMap(new HashMap<>(addressSnapshot));
    }

    public String getBuyerNote() {
        return buyerNote;
    }

    public Instant getPaymentDeadline() {
        return paymentDeadline;
    }

    public Instant getPaidAt() {
        return paidAt;
    }

    public Instant getCompletedAt() {
        return completedAt;
    }
}
