package com.tidemall.settlement.domain;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface LedgerEntryRepository {

    Optional<LedgerEntry> findByOrderIdAndEntryType(UUID orderId, LedgerEntryType entryType);

    List<LedgerEntry> findByOrderId(UUID orderId);

    Page<LedgerEntry> findByMerchantId(UUID merchantId, Pageable pageable);

    Page<LedgerEntry> search(UUID merchantId, UUID orderId, LedgerEntryType entryType, LedgerStatus status,
                             Pageable pageable);

    Page<LedgerEntry> searchInRange(UUID merchantId, UUID orderId, LedgerEntryType entryType, LedgerStatus status,
                                    Instant createdFrom, Instant createdTo, Pageable pageable);

    long sumAmountByMerchantIdAndStatusIn(UUID merchantId, Collection<LedgerStatus> statuses);

    long sumAmountByMerchantIdAndEntryTypeAndStatus(UUID merchantId, LedgerEntryType entryType,
                                                    LedgerStatus status);

    LedgerEntry save(LedgerEntry entry);
}
