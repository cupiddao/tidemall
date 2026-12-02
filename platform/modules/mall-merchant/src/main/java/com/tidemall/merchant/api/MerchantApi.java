package com.tidemall.merchant.api;

import com.tidemall.common.core.PageResult;

import java.time.Instant;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

public interface MerchantApi {

    MerchantView apply(UUID ownerUserId, ApplyCommand command);

    MerchantView get(UUID merchantId);

    Optional<MerchantView> findByOwner(UUID ownerUserId);

    PageResult<MerchantView> list(String status, int page, int size);

    MerchantView approve(UUID merchantId, UUID reviewerId);

    MerchantView reject(UUID merchantId, UUID reviewerId, String reason);

    MerchantView suspend(UUID merchantId, UUID reviewerId, String reason);

    MerchantView resume(UUID merchantId, UUID reviewerId);

    MerchantView updateCommission(UUID merchantId, int commissionBps, UUID reviewerId);

    /**
     * Rotates the merchant payout address after the caller has verified that the
     * owner signed the change. Only ACTIVE merchants, a lowercase 0x-address and
     * a globally unique destination are accepted. An audit row is appended in
     * the same transaction.
     */
    MerchantView updatePayoutAddress(UUID merchantId, String newAddress, UUID actorUserId);

    PageResult<PayoutAddressChangeView> payoutAddressChanges(UUID merchantId, int page, int size);

    boolean isMember(UUID merchantId, UUID userId);

    void requireMember(UUID merchantId, UUID userId);

    void requireActive(UUID merchantId);

    record ApplyCommand(
            String name,
            String slug,
            String type,
            String payoutAddress,
            String contactName,
            String contactPhone,
            Map<String, Object> kyc) {
    }

    record MerchantView(
            UUID id,
            UUID ownerUserId,
            String name,
            String slug,
            String type,
            String status,
            int commissionBps,
            String payoutAddress,
            String contactName,
            String contactPhone,
            String reviewNote,
            Instant createdAt,
            Instant updatedAt) {
    }

    record PayoutAddressChangeView(
            UUID id,
            UUID merchantId,
            String oldAddress,
            String newAddress,
            UUID changedBy,
            Instant createdAt) {
    }
}
