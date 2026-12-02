package com.tidemall.merchant.domain;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

import java.util.Optional;
import java.util.UUID;

public interface MerchantRepository {

    Optional<Merchant> findById(UUID id);

    Optional<Merchant> findFirstByOwnerUserIdAndStatus(UUID ownerUserId, MerchantStatus status);

    Optional<Merchant> findFirstByOwnerUserIdAndStatusNot(UUID ownerUserId, MerchantStatus status);

    Optional<Merchant> findFirstByOwnerUserIdOrderByCreatedAtDesc(UUID ownerUserId);

    boolean existsBySlug(String slug);

    boolean existsByPayoutAddress(String payoutAddress);

    boolean existsBySlugAndIdNot(String slug, UUID id);

    boolean existsByPayoutAddressAndIdNot(String payoutAddress, UUID id);

    Merchant save(Merchant merchant);

    Page<Merchant> findAll(MerchantStatus status, Pageable pageable);
}
