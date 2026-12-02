package com.tidemall.payment.infra;

import com.tidemall.payment.domain.PaymentIntent;
import com.tidemall.payment.domain.PaymentIntentRepository;
import com.tidemall.payment.domain.PaymentStatus;
import jakarta.persistence.criteria.Predicate;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public interface JpaPaymentIntentRepository extends JpaRepository<PaymentIntent, UUID>, PaymentIntentRepository,
        JpaSpecificationExecutor<PaymentIntent> {

    @Override
    Optional<PaymentIntent> findByOrderId(UUID orderId);

    @Override
    Optional<PaymentIntent> findByOrderNo(String orderNo);

    @Override
    Optional<PaymentIntent> findByOrderKey(byte[] orderKey);

    @Override
    List<PaymentIntent> findByStatus(PaymentStatus status);

    @Override
    @Query("""
            select i from PaymentIntent i
             where i.chainId = :chainId
               and i.confirmedAt >= :fromInclusive
               and i.confirmedAt < :toExclusive
             order by i.confirmedAt asc
            """)
    List<PaymentIntent> findConfirmedBetween(@Param("chainId") long chainId,
                                             @Param("fromInclusive") Instant fromInclusive,
                                             @Param("toExclusive") Instant toExclusive);

    @Override
    List<PaymentIntent> findByStatusAndExpiresAtBefore(PaymentStatus status, Instant expiresAt);

    @Override
    List<PaymentIntent> findByChainIdAndStatusInAndBlockNumberIsNotNull(long chainId,
                                                                        Collection<PaymentStatus> statuses);

    @Override
    List<PaymentIntent> findByChainIdAndBlockNumberGreaterThanEqual(long chainId, long blockNumber);

    @Override
    boolean existsByMerchantAddressAndStatusIn(String merchantAddress, Collection<PaymentStatus> statuses);

    @Override
    default Page<PaymentIntent> search(String orderNo, PaymentStatus status, Pageable pageable) {
        return searchInRange(orderNo, status, null, null, pageable);
    }

    @Override
    default Page<PaymentIntent> searchInRange(String orderNo, PaymentStatus status, Instant createdFrom,
                                              Instant createdTo, Pageable pageable) {
        Specification<PaymentIntent> spec = (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();
            if (orderNo != null && !orderNo.isBlank()) {
                predicates.add(cb.equal(root.get("orderNo"), orderNo.trim()));
            }
            if (status != null) {
                predicates.add(cb.equal(root.get("status"), status));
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
}
