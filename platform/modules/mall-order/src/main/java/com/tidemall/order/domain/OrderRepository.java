package com.tidemall.order.domain;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface OrderRepository {

    Optional<Order> findById(UUID id);

    Optional<Order> findByOrderNo(String orderNo);

    Optional<Order> findByOrderNoAndBuyerId(String orderNo, UUID buyerId);

    Optional<Order> findByOrderNoAndMerchantId(String orderNo, UUID merchantId);

    Optional<Order> findByBuyerIdAndIdempotencyKey(UUID buyerId, String idempotencyKey);

    boolean existsByOrderNo(String orderNo);

    Page<Order> findByBuyerId(UUID buyerId, Pageable pageable);

    Page<Order> findByBuyerIdAndStatus(UUID buyerId, OrderStatus status, Pageable pageable);

    Page<Order> findByMerchantId(UUID merchantId, Pageable pageable);

    Page<Order> findByMerchantIdAndStatus(UUID merchantId, OrderStatus status, Pageable pageable);

    /**
     * Combined merchant query. {@code status} and {@code orderNo} are optional; the order number is
     * matched case-insensitively as a contains pattern with LIKE wildcards escaped.
     */
    Page<Order> searchForMerchant(UUID merchantId, OrderStatus status, String orderNo, Pageable pageable);

    boolean existsByMerchantIdAndStatus(UUID merchantId, OrderStatus status);

    Page<Order> search(String orderNo, OrderStatus status, UUID merchantId, UUID buyerId,
                       Instant createdFrom, Instant createdTo, Pageable pageable);

    List<Order> findAllByIds(Collection<UUID> ids);

    List<Order> findByStatusAndPaymentDeadlineBeforeOrderByPaymentDeadlineAsc(
            OrderStatus status, Instant deadline, Pageable pageable);

    List<Order> findByMerchantIdAndStatusIn(UUID merchantId, Collection<OrderStatus> statuses);

    List<Order> findByStatusIn(Collection<OrderStatus> statuses, Pageable pageable);

    Order save(Order order);

    void flush();
}
