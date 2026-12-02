package com.tidemall.merchant.infra;

import com.tidemall.merchant.domain.MerchantStaff;
import com.tidemall.merchant.domain.MerchantStaffRepository;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.Optional;
import java.util.UUID;

@Repository
public interface JpaMerchantStaffRepository extends JpaRepository<MerchantStaff, UUID>, MerchantStaffRepository {

    @Override
    Optional<MerchantStaff> findByMerchantIdAndUserId(UUID merchantId, UUID userId);

    @Override
    boolean existsByMerchantIdAndUserIdAndStatus(UUID merchantId, UUID userId, String status);
}
