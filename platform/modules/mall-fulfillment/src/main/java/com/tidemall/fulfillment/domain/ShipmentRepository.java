package com.tidemall.fulfillment.domain;

import org.springframework.data.domain.Pageable;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface ShipmentRepository {

    Optional<Shipment> findByOrderId(UUID orderId);

    List<Shipment> findByStatusAndShippedAtBeforeOrderByShippedAtAsc(
            ShipmentStatus status, Instant shippedBefore, Pageable pageable);

    Shipment save(Shipment shipment);
}
