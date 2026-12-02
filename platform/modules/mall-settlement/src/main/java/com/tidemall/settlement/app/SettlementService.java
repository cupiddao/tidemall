package com.tidemall.settlement.app;

import com.tidemall.common.core.BizException;
import com.tidemall.common.core.CommonErrorCode;
import com.tidemall.common.core.PageResult;
import com.tidemall.merchant.api.MerchantApi;
import com.tidemall.order.api.OrderApi;
import com.tidemall.settlement.api.SettlementApi;
import com.tidemall.settlement.api.SettlementErrorCode;
import com.tidemall.settlement.domain.LedgerEntry;
import com.tidemall.settlement.domain.LedgerEntryRepository;
import com.tidemall.settlement.domain.LedgerEntryType;
import com.tidemall.settlement.domain.LedgerStatus;
import com.tidemall.settlement.domain.Payout;
import com.tidemall.settlement.domain.PayoutRepository;
import com.tidemall.settlement.domain.PayoutStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.security.SecureRandom;
import java.time.Instant;
import java.util.EnumSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;

@Service
public class SettlementService implements SettlementApi {

    private static final int MAX_PAGE_SIZE = 100;
    private static final int MAX_SYNC_BATCH = 500;
    private static final SecureRandom RANDOM = new SecureRandom();
    private static final Set<PayoutStatus> RESERVED_STATUSES = EnumSet.of(PayoutStatus.REQUESTED,
            PayoutStatus.SUBMITTED);

    private final LedgerEntryRepository ledger;
    private final PayoutRepository payouts;
    private final OrderApi orderApi;
    private final MerchantApi merchantApi;
    private final SettlementProperties properties;

    public SettlementService(LedgerEntryRepository ledger, PayoutRepository payouts, OrderApi orderApi,
                             MerchantApi merchantApi, SettlementProperties properties) {
        this.ledger = ledger;
        this.payouts = payouts;
        this.orderApi = orderApi;
        this.merchantApi = merchantApi;
        this.properties = properties;
    }

    @Override
    @Transactional
    public void syncOrder(UUID orderId) {
        sync(orderApi.getSettlementOrder(orderId));
    }

    @Override
    @Transactional
    public int syncMerchant(UUID merchantId) {
        requireMerchantId(merchantId);
        List<OrderApi.SettlementOrder> orders = orderApi.listSettlementOrders(merchantId);
        orders.forEach(this::sync);
        return orders.size();
    }

    @Override
    @Transactional
    public int syncAll(int limit) {
        if (limit < 1 || limit > MAX_SYNC_BATCH) {
            throw new BizException(CommonErrorCode.VALIDATION_FAILED,
                    "limit must be between 1 and " + MAX_SYNC_BATCH);
        }
        List<OrderApi.SettlementOrder> orders = orderApi.listSettlementOrders(limit);
        orders.forEach(this::sync);
        return orders.size();
    }

    @Override
    @Transactional
    public BalanceView balance(UUID merchantId) {
        syncMerchant(merchantId);
        MerchantApi.MerchantView merchant = merchantApi.get(merchantId);
        long grossAvailable = ledger.sumAmountByMerchantIdAndStatusIn(merchantId,
                EnumSet.of(LedgerStatus.AVAILABLE));
        long pending = ledger.sumAmountByMerchantIdAndStatusIn(merchantId,
                EnumSet.of(LedgerStatus.PENDING));
        long paidOut = -ledger.sumAmountByMerchantIdAndEntryTypeAndStatus(merchantId,
                LedgerEntryType.PAYOUT, LedgerStatus.PAID);
        long reserved = payouts.sumAmountByMerchantIdAndStatusIn(merchantId, RESERVED_STATUSES);
        long available = grossAvailable - paidOut;
        long withdrawable = Math.max(0, available - reserved);
        return new BalanceView(merchantId, merchant.payoutAddress(), pending, available, reserved,
                withdrawable, paidOut, properties.getChainId(), properties.getRouterAddress());
    }

    @Override
    public PageResult<LedgerEntryView> entries(UUID merchantId, int page, int size) {
        requireMerchantId(merchantId);
        validatePaging(page, size);
        Page<LedgerEntry> result = ledger.findByMerchantId(merchantId,
                PageRequest.of(page - 1, size, Sort.by(Sort.Direction.DESC, "createdAt")));
        return new PageResult<>(result.getContent().stream().map(SettlementService::toEntryView).toList(),
                page, size, result.getTotalElements());
    }

    @Override
    @Transactional
    public PayoutView requestPayout(UUID merchantId, long amountMinor) {
        requireMerchantId(merchantId);
        if (amountMinor <= 0) {
            throw new BizException(SettlementErrorCode.SETTLEMENT_AMOUNT_INVALID,
                    "payout amount must be positive");
        }
        BalanceView balance = balance(merchantId);
        if (amountMinor != balance.withdrawableMinor()) {
            throw new BizException(SettlementErrorCode.SETTLEMENT_BALANCE_INSUFFICIENT,
                    "payout amount must equal withdrawable balance " + balance.withdrawableMinor());
        }
        MerchantApi.MerchantView merchant = merchantApi.get(merchantId);
        Payout payout = payouts.save(Payout.request(nextPayoutNo(), merchantId, merchant.payoutAddress(),
                amountMinor));
        return toPayoutView(payout);
    }

    @Override
    @Transactional
    public PayoutView submitPayout(UUID merchantId, String payoutNo, String txHash) {
        requireMerchantId(merchantId);
        String hash = requireText(txHash, "txHash", 80);
        Payout payout = payouts.findByPayoutNoAndMerchantId(requireText(payoutNo, "payoutNo", 64), merchantId)
                .orElseThrow(() -> new BizException(SettlementErrorCode.SETTLEMENT_PAYOUT_NOT_FOUND,
                        "payout not found"));
        payout.submit(hash);
        return toPayoutView(payouts.save(payout));
    }

    @Override
    @Transactional
    public PayoutView confirmWithdrawal(long chainId, String payoutAddress, long amountMinor, String txHash) {
        if (payoutAddress == null || payoutAddress.isBlank() || amountMinor <= 0) {
            return null;
        }
        Payout payout = payouts
                .findFirstByPayoutAddressIgnoreCaseAndStatusInAndAmountMinorOrderByCreatedAtAsc(
                        payoutAddress.trim(), RESERVED_STATUSES, amountMinor)
                .orElse(null);
        if (payout == null) {
            return null;
        }
        payout.confirm(chainId, txHash);
        payouts.save(payout);
        ledger.save(LedgerEntry.payout(payout.getMerchantId(), amountMinor));
        return toPayoutView(payout);
    }

    @Override
    public PageResult<PayoutView> payouts(UUID merchantId, int page, int size) {
        requireMerchantId(merchantId);
        validatePaging(page, size);
        Page<Payout> result = payouts.findByMerchantId(merchantId,
                PageRequest.of(page - 1, size, Sort.by(Sort.Direction.DESC, "createdAt")));
        return new PageResult<>(result.getContent().stream().map(SettlementService::toPayoutView).toList(),
                page, size, result.getTotalElements());
    }

    @Override
    public PageResult<LedgerEntryView> searchEntries(UUID merchantId, UUID orderId, String entryType,
                                                     String status, int page, int size) {
        validatePaging(page, size);
        LedgerEntryType type = parseEntryType(entryType);
        LedgerStatus ledgerStatus = parseLedgerStatus(status);
        Page<LedgerEntry> result = ledger.search(merchantId, orderId, type, ledgerStatus,
                PageRequest.of(page - 1, size, Sort.by(Sort.Direction.DESC, "createdAt")));
        return new PageResult<>(result.getContent().stream().map(SettlementService::toEntryView).toList(),
                page, size, result.getTotalElements());
    }

    @Override
    public PageResult<LedgerEntryView> searchEntries(UUID merchantId, UUID orderId, String entryType,
                                                     String status, Instant createdFrom, Instant createdTo,
                                                     int page, int size) {
        validatePaging(page, size);
        validateTimeRange(createdFrom, createdTo);
        LedgerEntryType type = parseEntryType(entryType);
        LedgerStatus ledgerStatus = parseLedgerStatus(status);
        Page<LedgerEntry> result = ledger.searchInRange(merchantId, orderId, type, ledgerStatus,
                createdFrom, createdTo, PageRequest.of(page - 1, size, Sort.by(Sort.Direction.DESC, "createdAt")));
        return new PageResult<>(result.getContent().stream().map(SettlementService::toEntryView).toList(),
                page, size, result.getTotalElements());
    }

    @Override
    public PageResult<PayoutView> searchPayouts(UUID merchantId, String status, int page, int size) {
        validatePaging(page, size);
        PayoutStatus filter = parsePayoutStatus(status);
        Page<Payout> result = payouts.search(merchantId, filter,
                PageRequest.of(page - 1, size, Sort.by(Sort.Direction.DESC, "createdAt")));
        return new PageResult<>(result.getContent().stream().map(SettlementService::toPayoutView).toList(),
                page, size, result.getTotalElements());
    }

    @Override
    public PageResult<PayoutView> searchPayouts(UUID merchantId, String status, Instant createdFrom,
                                                Instant createdTo, int page, int size) {
        validatePaging(page, size);
        validateTimeRange(createdFrom, createdTo);
        PayoutStatus filter = parsePayoutStatus(status);
        Page<Payout> result = payouts.searchInRange(merchantId, filter, createdFrom, createdTo,
                PageRequest.of(page - 1, size, Sort.by(Sort.Direction.DESC, "createdAt")));
        return new PageResult<>(result.getContent().stream().map(SettlementService::toPayoutView).toList(),
                page, size, result.getTotalElements());
    }

    @Override
    @Transactional
    public PayoutView cancelPayout(String payoutNo, String reason) {
        String normalizedNo = requireText(payoutNo, "payoutNo", 64);
        validateReason(reason);
        Payout payout = payouts.findByPayoutNo(normalizedNo)
                .orElseThrow(() -> new BizException(SettlementErrorCode.SETTLEMENT_PAYOUT_NOT_FOUND,
                        "payout not found"));
        if (payout.getStatus() == PayoutStatus.CANCELLED) {
            return toPayoutView(payout);
        }
        payout.cancel();
        return toPayoutView(payouts.save(payout));
    }

    private void sync(OrderApi.SettlementOrder order) {
        if (order == null || order.paidAt() == null) {
            return;
        }
        LedgerEntry sale = upsert(order, LedgerEntryType.SALE, order.totalMinor());
        LedgerEntry commission = upsert(order, LedgerEntryType.COMMISSION, -order.commissionMinor());
        if ("COMPLETED".equals(order.status())) {
            release(sale);
            release(commission);
        } else if ("REFUNDED".equals(order.status())) {
            reverse(sale);
            reverse(commission);
        }
    }

    private LedgerEntry upsert(OrderApi.SettlementOrder order, LedgerEntryType type, long amountMinor) {
        return ledger.findByOrderIdAndEntryType(order.id(), type)
                .orElseGet(() -> ledger.save(LedgerEntry.orderEntry(order.merchantId(), order.id(),
                        type, amountMinor)));
    }

    private void release(LedgerEntry entry) {
        if (entry.getStatus() == LedgerStatus.PENDING) {
            entry.release();
            ledger.save(entry);
        }
    }

    private void reverse(LedgerEntry entry) {
        if (entry.getStatus() != LedgerStatus.REVERSED) {
            entry.reverse();
            ledger.save(entry);
        }
    }

    private static LedgerEntryView toEntryView(LedgerEntry entry) {
        return new LedgerEntryView(entry.getId(), entry.getOrderId(), entry.getEntryType().name(),
                entry.getAmountMinor(), entry.getStatus().name(), entry.getAvailableAt(),
                entry.getCreatedAt());
    }

    private static PayoutView toPayoutView(Payout payout) {
        return new PayoutView(payout.getId(), payout.getPayoutNo(), payout.getMerchantId(),
                payout.getPayoutAddress(), payout.getAmountMinor(), payout.getStatus().name(),
                payout.getChainId(), payout.getTxHash(), payout.getSubmittedAt(), payout.getConfirmedAt(),
                payout.getCreatedAt());
    }

    private static void requireMerchantId(UUID merchantId) {
        if (merchantId == null) {
            throw new BizException(CommonErrorCode.VALIDATION_FAILED, "merchantId is required");
        }
    }

    private static void validateTimeRange(Instant createdFrom, Instant createdTo) {
        if (createdFrom != null && createdTo != null && createdFrom.isAfter(createdTo)) {
            throw new BizException(CommonErrorCode.VALIDATION_FAILED,
                    "createdFrom must not be after createdTo");
        }
    }

    private static void validatePaging(int page, int size) {
        if (page < 1 || size < 1 || size > MAX_PAGE_SIZE) {
            throw new BizException(CommonErrorCode.VALIDATION_FAILED,
                    "page must be >= 1 and size must be between 1 and " + MAX_PAGE_SIZE);
        }
    }

    private static String requireText(String value, String field, int maxLength) {
        if (value == null || value.isBlank()) {
            throw new BizException(CommonErrorCode.VALIDATION_FAILED, field + " is required");
        }
        String trimmed = value.trim();
        if (trimmed.length() > maxLength) {
            throw new BizException(CommonErrorCode.VALIDATION_FAILED,
                    field + " must not exceed " + maxLength + " chars");
        }
        return trimmed;
    }

    private static void validateReason(String reason) {
        if (reason != null && reason.length() > 500) {
            throw new BizException(CommonErrorCode.VALIDATION_FAILED, "reason must not exceed 500 chars");
        }
    }

    private static LedgerEntryType parseEntryType(String entryType) {
        if (entryType == null || entryType.isBlank()) {
            return null;
        }
        try {
            return LedgerEntryType.valueOf(entryType.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException ex) {
            throw new BizException(CommonErrorCode.VALIDATION_FAILED, "unsupported ledger entry type");
        }
    }

    private static LedgerStatus parseLedgerStatus(String status) {
        if (status == null || status.isBlank()) {
            return null;
        }
        try {
            return LedgerStatus.valueOf(status.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException ex) {
            throw new BizException(CommonErrorCode.VALIDATION_FAILED, "unsupported ledger status");
        }
    }

    private static PayoutStatus parsePayoutStatus(String status) {
        if (status == null || status.isBlank()) {
            return null;
        }
        try {
            return PayoutStatus.valueOf(status.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException ex) {
            throw new BizException(CommonErrorCode.VALIDATION_FAILED, "unsupported payout status");
        }
    }

    private static String nextPayoutNo() {
        return "PO" + Instant.now().getEpochSecond()
                + String.format("%06X", RANDOM.nextInt(0x1000000));
    }
}
