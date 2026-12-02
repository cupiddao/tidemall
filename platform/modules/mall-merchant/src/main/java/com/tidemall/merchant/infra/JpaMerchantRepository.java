package com.tidemall.merchant.infra;

import com.tidemall.merchant.domain.Merchant;
import com.tidemall.merchant.domain.MerchantRepository;
import com.tidemall.merchant.domain.MerchantStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.Optional;
import java.util.UUID;

@Repository
public interface JpaMerchantRepository extends JpaRepository<Merchant, UUID>, MerchantRepository {

    @Override
    Optional<Merchant> findFirstByOwnerUserIdAndStatus(UUID ownerUserId, MerchantStatus status);

    @Override
    Optional<Merchant> findFirstByOwnerUserIdAndStatusNot(UUID ownerUserId, MerchantStatus status);

    @Override
    Optional<Merchant> findFirstByOwnerUserIdOrderByCreatedAtDesc(UUID ownerUserId);

    @Override
    boolean existsBySlug(String slug);

    @Override
    boolean existsByPayoutAddress(String payoutAddress);

    @Override
    boolean existsBySlugAndIdNot(String slug, UUID id);

    @Override
    boolean existsByPayoutAddressAndIdNot(String payoutAddress, UUID id);

    Page<Merchant> findByStatus(MerchantStatus status, Pageable pageable);

    @Override
    default Page<Merchant> findAll(MerchantStatus status, Pageable pageable) {
        return status == null ? findAll(pageable) : findByStatus(status, pageable);
    }
}
