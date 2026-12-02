package com.tidemall.settlement.domain;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

import java.time.Instant;
import java.util.Collection;
import java.util.Optional;
import java.util.UUID;

public interface PayoutRepository {

    Optional<Payout> findByPayoutNo(String payoutNo);

    Optional<Payout> findByPayoutNoAndMerchantId(String payoutNo, UUID merchantId);

    Optional<Payout> findFirstByPayoutAddressIgnoreCaseAndStatusInAndAmountMinorOrderByCreatedAtAsc(
            String payoutAddress, Collection<PayoutStatus> statuses, long amountMinor);

    Page<Payout> findByMerchantId(UUID merchantId, Pageable pageable);

    Page<Payout> search(UUID merchantId, PayoutStatus status, Pageable pageable);

    Page<Payout> searchInRange(UUID merchantId, PayoutStatus status, Instant createdFrom, Instant createdTo,
                               Pageable pageable);

    long sumAmountByMerchantIdAndStatusIn(UUID merchantId, Collection<PayoutStatus> statuses);

    Payout save(Payout payout);
}
