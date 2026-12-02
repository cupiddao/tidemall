package com.tidemall.merchant.domain;

import java.util.Optional;
import java.util.UUID;

public interface MerchantStaffRepository {

    Optional<MerchantStaff> findByMerchantIdAndUserId(UUID merchantId, UUID userId);

    boolean existsByMerchantIdAndUserIdAndStatus(UUID merchantId, UUID userId, String status);

    MerchantStaff save(MerchantStaff staff);
}
