package com.tidemall.fulfillment.api;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

public interface FulfillmentApi {

    ShipmentView ship(UUID merchantId, String orderNo, String carrier, String trackingNo);

    ShipmentView getForBuyer(UUID buyerId, String orderNo);

    /**
     * Platform-admin lookup by order id; empty when the order has not been shipped yet.
     */
    Optional<ShipmentView> findShipment(UUID orderId);

    /**
     * Merchant-scoped lookup by order number. The order must belong to {@code merchantId}
     * (otherwise {@code ORDER_NOT_FOUND} is raised); empty means the order exists but has not
     * been shipped yet.
     */
    Optional<ShipmentView> findForMerchant(UUID merchantId, String orderNo);

    void markDelivered(UUID orderId);

    int autoComplete(Instant shippedBefore, int limit);

    record ShipmentView(UUID id,
                        String shipmentNo,
                        UUID orderId,
                        UUID merchantId,
                        String carrier,
                        String trackingNo,
                        String status,
                        Instant shippedAt,
                        Instant deliveredAt) {
    }
}
