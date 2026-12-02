package com.tidemall.order.domain;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface OrderAfterSaleRepository {

    OrderAfterSale save(OrderAfterSale afterSale);

    boolean existsByOrderId(UUID orderId);

    Optional<OrderAfterSale> findByOrderId(UUID orderId);

    Optional<OrderAfterSale> findByAftersaleNo(String aftersaleNo);

    List<OrderAfterSale> findByStatusOrderByCreatedAtAsc(String status, Pageable pageable);

    Page<OrderAfterSale> search(String status, Pageable pageable);
}
