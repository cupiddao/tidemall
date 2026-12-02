package com.tidemall.merchant.domain;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

import java.util.UUID;

public interface PayoutAddressChangeRepository {

    PayoutAddressChange save(PayoutAddressChange change);

    Page<PayoutAddressChange> findByMerchantId(UUID merchantId, Pageable pageable);
}
