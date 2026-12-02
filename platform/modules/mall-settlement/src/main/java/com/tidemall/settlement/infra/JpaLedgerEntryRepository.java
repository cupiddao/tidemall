package com.tidemall.settlement.infra;

import com.tidemall.settlement.domain.LedgerEntry;
import com.tidemall.settlement.domain.LedgerEntryRepository;
import com.tidemall.settlement.domain.LedgerEntryType;
import com.tidemall.settlement.domain.LedgerStatus;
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
public interface JpaLedgerEntryRepository extends JpaRepository<LedgerEntry, UUID>, LedgerEntryRepository,
        JpaSpecificationExecutor<LedgerEntry> {

    @Override
    Optional<LedgerEntry> findByOrderIdAndEntryType(UUID orderId, LedgerEntryType entryType);

    @Override
    List<LedgerEntry> findByOrderId(UUID orderId);

    @Override
    Page<LedgerEntry> findByMerchantId(UUID merchantId, Pageable pageable);

    @Override
    @Query("select coalesce(sum(e.amountMinor), 0) from LedgerEntry e "
            + "where e.merchantId = :merchantId and e.status in :statuses")
    long sumAmountByMerchantIdAndStatusIn(@Param("merchantId") UUID merchantId,
                                          @Param("statuses") Collection<LedgerStatus> statuses);

    @Override
    @Query("select coalesce(sum(e.amountMinor), 0) from LedgerEntry e "
            + "where e.merchantId = :merchantId and e.entryType = :entryType and e.status = :status")
    long sumAmountByMerchantIdAndEntryTypeAndStatus(@Param("merchantId") UUID merchantId,
                                                    @Param("entryType") LedgerEntryType entryType,
                                                    @Param("status") LedgerStatus status);

    @Override
    default Page<LedgerEntry> search(UUID merchantId, UUID orderId, LedgerEntryType entryType,
                                     LedgerStatus status, Pageable pageable) {
        return searchInRange(merchantId, orderId, entryType, status, null, null, pageable);
    }

    @Override
    default Page<LedgerEntry> searchInRange(UUID merchantId, UUID orderId, LedgerEntryType entryType,
                                            LedgerStatus status, Instant createdFrom, Instant createdTo,
                                            Pageable pageable) {
        Specification<LedgerEntry> spec = (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();
            if (merchantId != null) {
                predicates.add(cb.equal(root.get("merchantId"), merchantId));
            }
            if (orderId != null) {
                predicates.add(cb.equal(root.get("orderId"), orderId));
            }
            if (entryType != null) {
                predicates.add(cb.equal(root.get("entryType"), entryType));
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
