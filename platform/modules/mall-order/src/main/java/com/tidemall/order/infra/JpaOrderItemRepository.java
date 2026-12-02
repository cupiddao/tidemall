package com.tidemall.order.infra;

import com.tidemall.order.domain.OrderItem;
import com.tidemall.order.domain.OrderItemRepository;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.Collection;
import java.util.List;
import java.util.UUID;

@Repository
public interface JpaOrderItemRepository extends JpaRepository<OrderItem, UUID>, OrderItemRepository {

    @Override
    List<OrderItem> findByOrderId(UUID orderId);

    @Override
    List<OrderItem> findByOrderIdIn(Collection<UUID> orderIds);
}
