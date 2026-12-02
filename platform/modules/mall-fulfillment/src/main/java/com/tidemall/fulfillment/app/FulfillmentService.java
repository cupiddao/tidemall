package com.tidemall.fulfillment.app;

import com.tidemall.common.core.BizException;
import com.tidemall.common.core.CommonErrorCode;
import com.tidemall.fulfillment.api.FulfillmentApi;
import com.tidemall.fulfillment.api.FulfillmentErrorCode;
import com.tidemall.fulfillment.domain.Shipment;
import com.tidemall.fulfillment.domain.ShipmentRepository;
import com.tidemall.fulfillment.domain.ShipmentStatus;
import com.tidemall.order.api.OrderApi;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.security.SecureRandom;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Service
public class FulfillmentService implements FulfillmentApi {

    private static final int MAX_BATCH = 200;
    private static final SecureRandom RANDOM = new SecureRandom();

    private final ShipmentRepository shipments;
    private final OrderApi orderApi;

    public FulfillmentService(ShipmentRepository shipments, OrderApi orderApi) {
        this.shipments = shipments;
        this.orderApi = orderApi;
    }

    @Override
    @Transactional
    public ShipmentView ship(UUID merchantId, String orderNo, String carrier, String trackingNo) {
        if (merchantId == null) {
            throw new BizException(CommonErrorCode.VALIDATION_FAILED, "merchantId is required");
        }
        String normalizedCarrier = requireText(carrier, "carrier", 64);
        String normalizedTracking = requireText(trackingNo, "trackingNo", 64);
        OrderApi.OrderView order = orderApi.getForMerchant(merchantId, requireText(orderNo, "orderNo", 64));
        Shipment existing = shipments.findByOrderId(order.id()).orElse(null);
        if (existing != null) {
            return toView(existing);
        }
        if (!"PAID".equals(order.status())) {
            throw new BizException(FulfillmentErrorCode.SHIPMENT_ORDER_NOT_SHIPPABLE,
                    "only paid orders can be shipped");
        }
        orderApi.ship(merchantId, order.orderNo());
        return toView(shipments.save(Shipment.create(nextShipmentNo(), order.id(), merchantId,
                normalizedCarrier, normalizedTracking)));
    }

    @Override
    public ShipmentView getForBuyer(UUID buyerId, String orderNo) {
        OrderApi.OrderView order = orderApi.get(buyerId, requireText(orderNo, "orderNo", 64));
        return shipments.findByOrderId(order.id())
                .map(FulfillmentService::toView)
                .orElseThrow(() -> new BizException(FulfillmentErrorCode.SHIPMENT_NOT_FOUND,
                        "shipment not found"));
    }

    @Override
    public Optional<ShipmentView> findShipment(UUID orderId) {
        if (orderId == null) {
            throw new BizException(CommonErrorCode.VALIDATION_FAILED, "orderId is required");
        }
        return shipments.findByOrderId(orderId).map(FulfillmentService::toView);
    }

    @Override
    public Optional<ShipmentView> findForMerchant(UUID merchantId, String orderNo) {
        if (merchantId == null) {
            throw new BizException(CommonErrorCode.VALIDATION_FAILED, "merchantId is required");
        }
        OrderApi.OrderView order = orderApi.getForMerchant(merchantId, requireText(orderNo, "orderNo", 64));
        return shipments.findByOrderId(order.id()).map(FulfillmentService::toView);
    }

    @Override
    @Transactional
    public void markDelivered(UUID orderId) {
        shipments.findByOrderId(orderId).ifPresent(shipment -> {
            shipment.markDelivered();
            shipments.save(shipment);
        });
    }

    @Override
    @Transactional
    public int autoComplete(Instant shippedBefore, int limit) {
        if (shippedBefore == null) {
            throw new BizException(CommonErrorCode.VALIDATION_FAILED, "shippedBefore is required");
        }
        if (limit < 1 || limit > MAX_BATCH) {
            throw new BizException(CommonErrorCode.VALIDATION_FAILED,
                    "limit must be between 1 and " + MAX_BATCH);
        }
        List<Shipment> due = shipments.findByStatusAndShippedAtBeforeOrderByShippedAtAsc(
                ShipmentStatus.SHIPPED, shippedBefore, PageRequest.of(0, limit));
        int completed = 0;
        for (Shipment shipment : due) {
            orderApi.completeBySystem(shipment.getOrderId());
            shipment.markDelivered();
            shipments.save(shipment);
            completed++;
        }
        return completed;
    }

    private static ShipmentView toView(Shipment shipment) {
        return new ShipmentView(shipment.getId(), shipment.getShipmentNo(), shipment.getOrderId(),
                shipment.getMerchantId(), shipment.getCarrier(), shipment.getTrackingNo(),
                shipment.getStatus().name(), shipment.getShippedAt(), shipment.getDeliveredAt());
    }

    private static String requireText(String value, String field, int maxLength) {
        if (value == null || value.isBlank()) {
            throw new BizException(FulfillmentErrorCode.SHIPMENT_INVALID, field + " is required");
        }
        String trimmed = value.trim();
        if (trimmed.length() > maxLength) {
            throw new BizException(FulfillmentErrorCode.SHIPMENT_INVALID,
                    field + " must not exceed " + maxLength + " chars");
        }
        return trimmed;
    }

    private static String nextShipmentNo() {
        return "SH" + Instant.now().getEpochSecond()
                + String.format("%06X", RANDOM.nextInt(0x1000000));
    }
}
