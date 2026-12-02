package com.tidemall.settlement.api;

import com.tidemall.common.core.PageResult;

import java.time.Instant;
import java.util.UUID;

public interface SettlementApi {

    void syncOrder(UUID orderId);

    int syncMerchant(UUID merchantId);

    int syncAll(int limit);

    BalanceView balance(UUID merchantId);

    PageResult<LedgerEntryView> entries(UUID merchantId, int page, int size);

    PayoutView requestPayout(UUID merchantId, long amountMinor);

    PayoutView submitPayout(UUID merchantId, String payoutNo, String txHash);

    PayoutView confirmWithdrawal(long chainId, String payoutAddress, long amountMinor, String txHash);

    PageResult<PayoutView> payouts(UUID merchantId, int page, int size);

    PageResult<LedgerEntryView> searchEntries(UUID merchantId, UUID orderId, String entryType, String status,
                                              int page, int size);

    PageResult<LedgerEntryView> searchEntries(UUID merchantId, UUID orderId, String entryType, String status,
                                              Instant createdFrom, Instant createdTo, int page, int size);

    PageResult<PayoutView> searchPayouts(UUID merchantId, String status, int page, int size);

    PageResult<PayoutView> searchPayouts(UUID merchantId, String status, Instant createdFrom, Instant createdTo,
                                         int page, int size);

    /**
     * Cancels a REQUESTED/SUBMITTED payout. Idempotent for an already cancelled payout.
     * Reserved balance is derived from payout status, so no ledger writes are required.
     */
    PayoutView cancelPayout(String payoutNo, String reason);

    record BalanceView(UUID merchantId,
                       String payoutAddress,
                       long pendingMinor,
                       long availableMinor,
                       long reservedMinor,
                       long withdrawableMinor,
                       long paidOutMinor,
                       long chainId,
                       String routerAddress) {
    }

    record LedgerEntryView(UUID id,
                           UUID orderId,
                           String entryType,
                           long amountMinor,
                           String status,
                           Instant availableAt,
                           Instant createdAt) {
    }

    record PayoutView(UUID id,
                      String payoutNo,
                      UUID merchantId,
                      String payoutAddress,
                      long amountMinor,
                      String status,
                      Long chainId,
                      String txHash,
                      Instant submittedAt,
                      Instant confirmedAt,
                      Instant createdAt) {
    }
}
