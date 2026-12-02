package com.tidemall.order.infra;

import com.tidemall.order.domain.OrderAfterSale;
import com.tidemall.order.domain.OrderAfterSaleRepository;
import jakarta.persistence.criteria.Predicate;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.stereotype.Repository;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public interface JpaOrderAfterSaleRepository
        extends JpaRepository<OrderAfterSale, UUID>, OrderAfterSaleRepository,
        JpaSpecificationExecutor<OrderAfterSale> {

    @Override
    boolean existsByOrderId(UUID orderId);

    @Override
    Optional<OrderAfterSale> findByOrderId(UUID orderId);

    @Override
    Optional<OrderAfterSale> findByAftersaleNo(String aftersaleNo);

    @Override
    List<OrderAfterSale> findByStatusOrderByCreatedAtAsc(String status, Pageable pageable);

    @Override
    default Page<OrderAfterSale> search(String status, Pageable pageable) {
        Specification<OrderAfterSale> spec = (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();
            if (status != null && !status.isBlank()) {
                predicates.add(cb.equal(root.get("status"), status.trim()));
            }
            return cb.and(predicates.toArray(new Predicate[0]));
        };
        return findAll(spec, pageable);
    }
}
