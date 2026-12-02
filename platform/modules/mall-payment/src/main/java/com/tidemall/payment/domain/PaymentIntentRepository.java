package com.tidemall.payment.domain;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface PaymentIntentRepository {

    Optional<PaymentIntent> findById(UUID id);

    Optional<PaymentIntent> findByOrderId(UUID orderId);

    Optional<PaymentIntent> findByOrderNo(String orderNo);

    Optional<PaymentIntent> findByOrderKey(byte[] orderKey);

    List<PaymentIntent> findByStatus(PaymentStatus status);

    /**
     * Intents confirmed on {@code chainId} within the half-open window
     * {@code [fromInclusive, toExclusive)}, ordered by {@code confirmedAt}.
     */
    List<PaymentIntent> findConfirmedBetween(long chainId, Instant fromInclusive, Instant toExclusive);

    Page<PaymentIntent> search(String orderNo, PaymentStatus status, Pageable pageable);

    Page<PaymentIntent> searchInRange(String orderNo, PaymentStatus status, Instant createdFrom,
                                      Instant createdTo, Pageable pageable);

    List<PaymentIntent> findByStatusAndExpiresAtBefore(PaymentStatus status, Instant expiresAt);

    List<PaymentIntent> findByChainIdAndStatusInAndBlockNumberIsNotNull(long chainId,
                                                                        Collection<PaymentStatus> statuses);

    List<PaymentIntent> findByChainIdAndBlockNumberGreaterThanEqual(long chainId, long blockNumber);

    long count();

    boolean existsByMerchantAddressAndStatusIn(String merchantAddress, Collection<PaymentStatus> statuses);

    PaymentIntent save(PaymentIntent intent);
}
