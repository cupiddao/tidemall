package com.tidemall.merchant.infra;

import com.tidemall.merchant.domain.PayoutAddressChange;
import com.tidemall.merchant.domain.PayoutAddressChangeRepository;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.UUID;

@Repository
public interface JpaPayoutAddressChangeRepository
        extends JpaRepository<PayoutAddressChange, UUID>, PayoutAddressChangeRepository {

    @Override
    Page<PayoutAddressChange> findByMerchantId(UUID merchantId, Pageable pageable);
}
