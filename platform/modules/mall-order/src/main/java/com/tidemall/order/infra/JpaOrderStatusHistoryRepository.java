package com.tidemall.order.infra;

import com.tidemall.order.domain.OrderStatusHistory;
import com.tidemall.order.domain.OrderStatusHistoryRepository;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.UUID;

@Repository
public interface JpaOrderStatusHistoryRepository
        extends JpaRepository<OrderStatusHistory, Long>, OrderStatusHistoryRepository {

    @Override
    List<OrderStatusHistory> findByOrderIdOrderByCreatedAtAsc(UUID orderId);
}
