package com.tidemall.order.domain;

import java.util.Collection;
import java.util.List;
import java.util.UUID;

public interface OrderItemRepository {

    List<OrderItem> findByOrderId(UUID orderId);

    List<OrderItem> findByOrderIdIn(Collection<UUID> orderIds);

    OrderItem save(OrderItem item);
}
