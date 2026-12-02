package com.tidemall.fulfillment.infra;

import com.tidemall.fulfillment.domain.Shipment;
import com.tidemall.fulfillment.domain.ShipmentRepository;
import com.tidemall.fulfillment.domain.ShipmentStatus;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public interface JpaShipmentRepository extends JpaRepository<Shipment, UUID>, ShipmentRepository {

    @Override
    Optional<Shipment> findByOrderId(UUID orderId);

    @Override
    List<Shipment> findByStatusAndShippedAtBeforeOrderByShippedAtAsc(
            ShipmentStatus status, Instant shippedBefore, Pageable pageable);
}
