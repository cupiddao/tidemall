package com.tidemall.settlement.infra;

import com.tidemall.settlement.domain.Payout;
import com.tidemall.settlement.domain.PayoutRepository;
import com.tidemall.settlement.domain.PayoutStatus;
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
public interface JpaPayoutRepository extends JpaRepository<Payout, UUID>, PayoutRepository,
        JpaSpecificationExecutor<Payout> {

    @Override
    Optional<Payout> findByPayoutNo(String payoutNo);

    @Override
    Optional<Payout> findByPayoutNoAndMerchantId(String payoutNo, UUID merchantId);

    @Override
    Optional<Payout> findFirstByPayoutAddressIgnoreCaseAndStatusInAndAmountMinorOrderByCreatedAtAsc(
            String payoutAddress, Collection<PayoutStatus> statuses, long amountMinor);

    @Override
    Page<Payout> findByMerchantId(UUID merchantId, Pageable pageable);

    @Override
    @Query("select coalesce(sum(p.amountMinor), 0) from Payout p "
            + "where p.merchantId = :merchantId and p.status in :statuses")
    long sumAmountByMerchantIdAndStatusIn(@Param("merchantId") UUID merchantId,
                                          @Param("statuses") Collection<PayoutStatus> statuses);

    @Override
    default Page<Payout> search(UUID merchantId, PayoutStatus status, Pageable pageable) {
        return searchInRange(merchantId, status, null, null, pageable);
    }

    @Override
    default Page<Payout> searchInRange(UUID merchantId, PayoutStatus status, Instant createdFrom, Instant createdTo,
                                       Pageable pageable) {
        Specification<Payout> spec = (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();
            if (merchantId != null) {
                predicates.add(cb.equal(root.get("merchantId"), merchantId));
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
