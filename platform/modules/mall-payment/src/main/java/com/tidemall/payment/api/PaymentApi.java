package com.tidemall.payment.api;

import com.tidemall.common.core.PageResult;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

public interface PaymentApi {

    PaymentIntentView createOrGet(UUID buyerId, String orderNo);

    PaymentIntentView getByOrderNo(UUID buyerId, String orderNo);

    /**
     * Platform-admin lookup without buyer scope.
     */
    Optional<PaymentIntentView> findIntentForAdmin(String orderNo);

    PageResult<PaymentIntentView> searchIntents(String status, String orderNo, int page, int size);

    PageResult<PaymentIntentView> searchIntents(String status, String orderNo, Instant createdFrom,
                                                Instant createdTo, int page, int size);

    PageResult<ReconReportView> listReconReports(LocalDate from, LocalDate to, int page, int size);

    void requireCommissionChangeAllowed(UUID merchantId, String merchantAddress);

    RefundView prepareRefund(String orderNo);

    void recordWithdrawal(ChainEventCommand command);

    PaymentIntentView ingestChainEvent(ChainEventCommand command);

    int refreshConfirmations(long chainId, long latestBlock);

    int expireIntents(int limit);

    int markReorgedFromBlock(long chainId, long fromBlock);

    int rollbackFromBlock(long chainId, long fromBlock);

    ReconReportView reconcile(LocalDate date);

    record PaymentIntentView(UUID id,
                             String orderNo,
                             String orderKey,
                             String status,
                             long chainId,
                             String tokenAddress,
                             int tokenDecimals,
                             String routerAddress,
                             String merchantAddress,
                             long amountMinor,
                             String chainAmount,
                             int feeBps,
                             long feeAmountMinor,
                             Instant expiresAt,
                             String txHash,
                             Long blockNumber,
                             int confirmations,
                             int requiredConfirmations,
                             Instant confirmedAt,
                             String refundTxHash,
                             Instant refundedAt) {
    }

    record RefundView(String orderNo,
                      String orderKey,
                      String status,
                      long chainId,
                      String tokenAddress,
                      int tokenDecimals,
                      String routerAddress,
                      String chainAmount,
                      String refundTxHash,
                      Instant requestedAt,
                      Instant refundedAt) {
    }

    record ChainEventCommand(long chainId,
                             long blockNumber,
                             String blockHash,
                             String txHash,
                             int logIndex,
                             String contractAddress,
                             String eventType,
                             String orderKey,
                             Map<String, Object> payload,
                             int confirmations) {
    }

    record ReconReportView(LocalDate reportDate,
                           long chainId,
                           int totalIntents,
                           int confirmedIntents,
                           int mismatches,
                           List<Map<String, Object>> details,
                           Instant createdAt) {
    }
}
