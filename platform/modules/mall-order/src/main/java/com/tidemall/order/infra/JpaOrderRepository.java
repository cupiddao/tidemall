package com.tidemall.order.infra;

import com.tidemall.order.domain.Order;
import com.tidemall.order.domain.OrderRepository;
import com.tidemall.order.domain.OrderStatus;
import jakarta.persistence.LockModeType;
import jakarta.persistence.criteria.Predicate;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.stereotype.Repository;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.UUID;

@Repository
public interface JpaOrderRepository extends JpaRepository<Order, UUID>, OrderRepository,
        JpaSpecificationExecutor<Order> {

    /**
     * LIKE escape character; chosen as '!' so it stays readable inside generated SQL literals.
     */
    char LIKE_ESCAPE_CHAR = '!';

    @Override
    Optional<Order> findByOrderNo(String orderNo);

    @Override
    Optional<Order> findByOrderNoAndBuyerId(String orderNo, UUID buyerId);

    @Override
    Optional<Order> findByOrderNoAndMerchantId(String orderNo, UUID merchantId);

    @Override
    Optional<Order> findByBuyerIdAndIdempotencyKey(UUID buyerId, String idempotencyKey);

    @Override
    boolean existsByOrderNo(String orderNo);

    @Override
    Page<Order> findByBuyerId(UUID buyerId, Pageable pageable);

    @Override
    Page<Order> findByBuyerIdAndStatus(UUID buyerId, OrderStatus status, Pageable pageable);

    @Override
    Page<Order> findByMerchantId(UUID merchantId, Pageable pageable);

    @Override
    Page<Order> findByMerchantIdAndStatus(UUID merchantId, OrderStatus status, Pageable pageable);

    @Override
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    List<Order> findByStatusAndPaymentDeadlineBeforeOrderByPaymentDeadlineAsc(
            OrderStatus status, Instant deadline, Pageable pageable);

    @Override
    List<Order> findByMerchantIdAndStatusIn(UUID merchantId, Collection<OrderStatus> statuses);

    @Override
    List<Order> findByStatusIn(Collection<OrderStatus> statuses, Pageable pageable);

    @Override
    default Page<Order> search(String orderNo, OrderStatus status, UUID merchantId, UUID buyerId,
                               Instant createdFrom, Instant createdTo, Pageable pageable) {
        Specification<Order> spec = (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();
            if (orderNo != null && !orderNo.isBlank()) {
                predicates.add(cb.equal(root.get("orderNo"), orderNo.trim()));
            }
            if (status != null) {
                predicates.add(cb.equal(root.get("status"), status));
            }
            if (merchantId != null) {
                predicates.add(cb.equal(root.get("merchantId"), merchantId));
            }
            if (buyerId != null) {
                predicates.add(cb.equal(root.get("buyerId"), buyerId));
            }
            if (createdFrom != null) {
                predicates.add(cb.greaterThanOrEqualTo(root.get("createdAt"), createdFrom));
            }
            if (createdTo != null) {
                predicates.add(cb.lessThanOrEqualTo(root.get("createdAt"), createdTo));
            }
            return cb.and(predicates.toArray(new Predicate[0]));
        };
        return findAll(spec, pageable);
    }

    @Override
    default Page<Order> searchForMerchant(UUID merchantId, OrderStatus status, String orderNo,
                                          Pageable pageable) {
        Specification<Order> spec = (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();
            predicates.add(cb.equal(root.get("merchantId"), merchantId));
            if (status != null) {
                predicates.add(cb.equal(root.get("status"), status));
            }
            if (orderNo != null && !orderNo.isBlank()) {
                predicates.add(cb.like(cb.lower(root.get("orderNo")),
                        likeContains(orderNo), LIKE_ESCAPE_CHAR));
            }
            return cb.and(predicates.toArray(new Predicate[0]));
        };
        return findAll(spec, pageable);
    }

    /**
     * Builds a case-insensitive contains pattern, escaping LIKE metacharacters so user input such as
     * {@code %} or {@code _} is treated literally.
     */
    static String likeContains(String keyword) {
        String normalized = keyword == null ? "" : keyword.trim().toLowerCase(Locale.ROOT);
        StringBuilder pattern = new StringBuilder(normalized.length() + 8).append('%');
        for (int i = 0; i < normalized.length(); i++) {
            char c = normalized.charAt(i);
            if (c == LIKE_ESCAPE_CHAR || c == '%' || c == '_') {
                pattern.append(LIKE_ESCAPE_CHAR);
            }
            pattern.append(c);
        }
        return pattern.append('%').toString();
    }

    @Override
    default List<Order> findAllByIds(Collection<UUID> ids) {
        if (ids == null || ids.isEmpty()) {
            return List.of();
        }
        return findAllById(ids);
    }
}
