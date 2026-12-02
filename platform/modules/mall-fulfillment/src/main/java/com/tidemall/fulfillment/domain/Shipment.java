package com.tidemall.fulfillment.domain;

import com.tidemall.common.persistence.BaseEntity;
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
@Table(name = "shipment", schema = "fulfillment")
public class Shipment extends BaseEntity {

    @Id
    private UUID id;

    @Column(name = "shipment_no", nullable = false, unique = true, updatable = false)
    private String shipmentNo;

    @Column(name = "order_id", nullable = false, unique = true, updatable = false)
    private UUID orderId;

    @Column(name = "merchant_id", nullable = false, updatable = false)
    private UUID merchantId;

    @Column(nullable = false)
    private String carrier;

    @Column(name = "tracking_no", nullable = false)
    private String trackingNo;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private ShipmentStatus status;

    @Column(name = "shipped_at", nullable = false)
    private Instant shippedAt;

    @Column(name = "delivered_at")
    private Instant deliveredAt;

    @Version
    @Column(nullable = false)
    private long version;

    protected Shipment() {
    }

    private Shipment(String shipmentNo, UUID orderId, UUID merchantId, String carrier, String trackingNo) {
        this.id = UUID.randomUUID();
        this.shipmentNo = shipmentNo;
        this.orderId = orderId;
        this.merchantId = merchantId;
        this.carrier = carrier;
        this.trackingNo = trackingNo;
        this.status = ShipmentStatus.SHIPPED;
        this.shippedAt = Instant.now();
    }

    public static Shipment create(String shipmentNo, UUID orderId, UUID merchantId,
                                  String carrier, String trackingNo) {
        return new Shipment(shipmentNo, orderId, merchantId, carrier, trackingNo);
    }

    public void markDelivered() {
        if (status == ShipmentStatus.DELIVERED) {
            return;
        }
        this.status = ShipmentStatus.DELIVERED;
        this.deliveredAt = Instant.now();
    }

    public UUID getId() {
        return id;
    }

    public String getShipmentNo() {
        return shipmentNo;
    }

    public UUID getOrderId() {
        return orderId;
    }

    public UUID getMerchantId() {
        return merchantId;
    }

    public String getCarrier() {
        return carrier;
    }

    public String getTrackingNo() {
        return trackingNo;
    }

    public ShipmentStatus getStatus() {
        return status;
    }

    public Instant getShippedAt() {
        return shippedAt;
    }

    public Instant getDeliveredAt() {
        return deliveredAt;
    }
}
