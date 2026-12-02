package com.tidemall.payment.app;

import com.tidemall.common.core.BizException;
import com.tidemall.common.core.CommonErrorCode;
import com.tidemall.common.core.Money;
import com.tidemall.common.core.PageResult;
import com.tidemall.merchant.api.MerchantApi;
import com.tidemall.order.api.OrderApi;
import com.tidemall.payment.api.PaymentApi;
import com.tidemall.payment.api.PaymentErrorCode;
import com.tidemall.payment.domain.ChainEvent;
import com.tidemall.payment.domain.ChainEventRepository;
import com.tidemall.payment.domain.PaymentIntent;
import com.tidemall.payment.domain.PaymentIntentRepository;
import com.tidemall.payment.domain.PaymentStatus;
import com.tidemall.payment.domain.ReconReport;
import com.tidemall.payment.domain.ReconReportRepository;
import com.tidemall.settlement.api.SettlementApi;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.web3j.crypto.Hash;
import org.web3j.utils.Numeric;

import java.math.BigInteger;
import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

@Service
public class PaymentService implements PaymentApi {

    private static final SecureRandom RANDOM = new SecureRandom();
    private static final int MAX_PAGE_SIZE = 100;
    private static final int MAX_RECON_RANGE_DAYS = 90;
    private static final String EVENT_ORDER_PAID = "OrderPaid";
    private static final String EVENT_ORDER_REFUNDED = "OrderRefunded";
    private static final String EVENT_WITHDRAWN = "Withdrawn";
    private static final List<String> PAID_ORDER_STATUSES = List.of(
            "PAID", "FULFILLING", "SHIPPED", "COMPLETED", "AFTER_SALE", "REFUNDING", "REFUNDED");
    /**
     * Statuses that still represent a settled on-chain payment. Intents in these
     * statuses count as "confirmed" for a recon day; a refunded payment is still a
     * confirmed payment, a reorged one is not.
     */
    private static final Set<PaymentStatus> CONFIRMED_STATUSES = Set.of(
            PaymentStatus.CONFIRMED, PaymentStatus.REFUND_PENDING, PaymentStatus.REFUNDED);

    private final PaymentIntentRepository intents;
    private final ChainEventRepository chainEvents;
    private final ReconReportRepository reconReports;
    private final OrderApi orderApi;
    private final MerchantApi merchantApi;
    private final SettlementApi settlementApi;
    private final PaymentProperties properties;

    public PaymentService(PaymentIntentRepository intents, ChainEventRepository chainEvents,
                          ReconReportRepository reconReports, OrderApi orderApi, MerchantApi merchantApi,
                          SettlementApi settlementApi, PaymentProperties properties) {
        this.intents = intents;
        this.chainEvents = chainEvents;
        this.reconReports = reconReports;
        this.orderApi = orderApi;
        this.merchantApi = merchantApi;
        this.settlementApi = settlementApi;
        this.properties = properties;
    }

    @Override
    @Transactional
    public PaymentIntentView createOrGet(UUID buyerId, String orderNo) {
        if (!properties.isEnabled()) {
            throw new BizException(PaymentErrorCode.PAYMENT_UNAVAILABLE, "payment is temporarily paused");
        }
        if (buyerId == null) {
            throw new BizException(CommonErrorCode.VALIDATION_FAILED, "buyerId is required");
        }
        OrderApi.PaymentOrder order = orderApi.getForPayment(requireOrderNo(orderNo));
        if (!buyerId.equals(order.buyerId())) {
            throw new BizException(PaymentErrorCode.PAYMENT_NOT_FOUND, "payment not found");
        }
        Optional<PaymentIntent> existing = intents.findByOrderId(order.id());
        if (existing.isPresent()) {
            return toView(existing.get());
        }
        if (!"AWAITING_PAYMENT".equals(order.status())) {
            throw new BizException(PaymentErrorCode.PAYMENT_ORDER_NOT_PAYABLE,
                    "order is not awaiting payment");
        }
        if (order.paymentDeadline().isBefore(Instant.now())) {
            throw new BizException(PaymentErrorCode.PAYMENT_EXPIRED, "order payment deadline has passed");
        }
        MerchantApi.MerchantView merchant = merchantApi.get(order.merchantId());
        if (!"ACTIVE".equals(merchant.status())) {
            throw new BizException(PaymentErrorCode.PAYMENT_ORDER_NOT_PAYABLE, "merchant is not active");
        }

        PaymentIntent intent = PaymentIntent.create(order.id(), order.orderNo(), newOrderKey(order.orderNo()),
                properties.getChainId(), properties.getTokenAddress(), properties.getTokenDecimals(),
                order.totalMinor(), order.commissionBps(), merchant.payoutAddress(), order.paymentDeadline());
        return toView(intents.save(intent));
    }

    @Override
    public PaymentIntentView getByOrderNo(UUID buyerId, String orderNo) {
        if (buyerId == null) {
            throw new BizException(CommonErrorCode.VALIDATION_FAILED, "buyerId is required");
        }
        OrderApi.PaymentOrder order = orderApi.getForPayment(requireOrderNo(orderNo));
        if (!buyerId.equals(order.buyerId())) {
            throw new BizException(PaymentErrorCode.PAYMENT_NOT_FOUND, "payment not found");
        }
        return intents.findByOrderId(order.id())
                .map(this::toView)
                .orElseThrow(() -> new BizException(PaymentErrorCode.PAYMENT_NOT_FOUND, "payment not found"));
    }

    @Override
    public Optional<PaymentIntentView> findIntentForAdmin(String orderNo) {
        return intents.findByOrderNo(requireOrderNo(orderNo)).map(this::toView);
    }

    @Override
    public PageResult<PaymentIntentView> searchIntents(String status, String orderNo, int page, int size) {
        validatePaging(page, size);
        PaymentStatus filter = parseStatus(status);
        String normalizedOrderNo = orderNo == null || orderNo.isBlank()
                ? null
                : orderNo.trim().toUpperCase(Locale.ROOT);
        Pageable pageable = PageRequest.of(page - 1, size, Sort.by(Sort.Direction.DESC, "createdAt"));
        Page<PaymentIntent> result = intents.search(normalizedOrderNo, filter, pageable);
        return new PageResult<>(result.getContent().stream().map(this::toView).toList(),
                page, size, result.getTotalElements());
    }

    @Override
    public PageResult<PaymentIntentView> searchIntents(String status, String orderNo, Instant createdFrom,
                                                       Instant createdTo, int page, int size) {
        validatePaging(page, size);
        if (createdFrom != null && createdTo != null && createdFrom.isAfter(createdTo)) {
            throw new BizException(PaymentErrorCode.PAYMENT_RECON_DATE_INVALID,
                    "createdFrom must not be after createdTo");
        }
        PaymentStatus filter = parseStatus(status);
        String normalizedOrderNo = orderNo == null || orderNo.isBlank()
                ? null
                : orderNo.trim().toUpperCase(Locale.ROOT);
        Pageable pageable = PageRequest.of(page - 1, size, Sort.by(Sort.Direction.DESC, "createdAt"));
        Page<PaymentIntent> result = intents.searchInRange(normalizedOrderNo, filter, createdFrom, createdTo, pageable);
        return new PageResult<>(result.getContent().stream().map(this::toView).toList(),
                page, size, result.getTotalElements());
    }

    @Override
    public PageResult<ReconReportView> listReconReports(LocalDate from, LocalDate to, int page, int size) {
        validatePaging(page, size);
        LocalDate end = to == null ? LocalDate.now() : to;
        LocalDate start = from == null ? end.minusDays(29) : from;
        if (start.isAfter(end)) {
            throw new BizException(PaymentErrorCode.PAYMENT_RECON_DATE_INVALID,
                    "from must not be after to");
        }
        if (ChronoUnit.DAYS.between(start, end) > MAX_RECON_RANGE_DAYS) {
            throw new BizException(PaymentErrorCode.PAYMENT_RECON_DATE_INVALID,
                    "recon range must not exceed " + MAX_RECON_RANGE_DAYS + " days");
        }
        Pageable pageable = PageRequest.of(page - 1, size,
                Sort.by(Sort.Order.desc("reportDate"), Sort.Order.desc("createdAt")));
        Page<ReconReport> result = reconReports.findByReportDateBetween(start, end, pageable);
        return new PageResult<>(result.getContent().stream().map(PaymentService::toReconView).toList(),
                page, size, result.getTotalElements());
    }

    @Override
    public void requireCommissionChangeAllowed(UUID merchantId, String merchantAddress) {
        if (merchantId != null && orderApi.hasAwaitingPaymentOrder(merchantId)) {
            throw new BizException(PaymentErrorCode.PAYMENT_RATE_CHANGE_BLOCKED,
                    "merchant has an order awaiting payment; finish or cancel it before changing commission");
        }
        String address = merchantAddress == null ? "" : merchantAddress.trim().toLowerCase(Locale.ROOT);
        List<PaymentStatus> openStatuses = java.util.Arrays.stream(PaymentStatus.values())
                .filter(status -> !status.isTerminal())
                .toList();
        if (!address.isEmpty() && intents.existsByMerchantAddressAndStatusIn(address, openStatuses)) {
            throw new BizException(PaymentErrorCode.PAYMENT_RATE_CHANGE_BLOCKED,
                    "merchant has an open payment intent; finish or expire it before changing commission");
        }
    }

    @Override
    @Transactional
    public RefundView prepareRefund(String orderNo) {
        OrderApi.PaymentOrder order = orderApi.getForPayment(requireOrderNo(orderNo));
        if (!"REFUNDING".equals(order.status())) {
            throw new BizException(PaymentErrorCode.PAYMENT_NOT_REFUNDABLE,
                    "order is not in refunding state");
        }
        PaymentIntent intent = intents.findByOrderId(order.id())
                .orElseThrow(() -> new BizException(PaymentErrorCode.PAYMENT_NOT_FOUND, "payment not found"));
        intent.requestRefund();
        intents.save(intent);
        String chainAmount = Money.usdt(intent.getAmountMinor())
                .toChainAmount(intent.getTokenDecimals()).toString();
        return new RefundView(intent.getOrderNo(), Numeric.toHexString(intent.getOrderKey()),
                intent.getStatus().name(), intent.getChainId(), intent.getTokenAddress(),
                intent.getTokenDecimals(), properties.getRouterAddress(), chainAmount,
                intent.getRefundTxHash(), intent.getRefundRequestedAt(), intent.getRefundedAt());
    }

    @Override
    @Transactional
    public void recordWithdrawal(ChainEventCommand command) {
        validateEvent(command);
        ChainEvent event = upsertEvent(command, null);
        if (event.isProcessed()) {
            // Replayed log: the payout snapshot is already confirmed, never re-apply it.
            chainEvents.save(event);
            return;
        }
        if (command.confirmations() >= requiredConfirmations()) {
            confirmWithdrawal(event, command);
        }
        chainEvents.save(event);
    }

    private void confirmWithdrawal(ChainEvent event, ChainEventCommand command) {
        Object merchant = command.payload().get("merchant");
        if (merchant == null) {
            throw new BizException(PaymentErrorCode.PAYMENT_EVENT_INVALID,
                    "withdrawal merchant is missing");
        }
        long amountMinor = Money.fromChainAmount(payloadAmount(command.payload()),
                properties.getTokenDecimals());
        settlementApi.confirmWithdrawal(command.chainId(), String.valueOf(merchant), amountMinor,
                command.txHash());
        event.markProcessed();
    }

    @Override
    @Transactional
    public PaymentIntentView ingestChainEvent(ChainEventCommand command) {
        validateEvent(command);
        byte[] orderKey = Numeric.hexStringToByteArray(command.orderKey());
        ChainEvent event = upsertEvent(command, orderKey);
        PaymentIntent intent = intents.findByOrderKey(orderKey)
                .orElseThrow(() -> new BizException(PaymentErrorCode.PAYMENT_NOT_FOUND,
                        "no payment intent for orderKey"));
        if (event.isProcessed() && !isReorgReplay(command, intent)) {
            // (chain_id, tx_hash, log_index) was already applied: this is a replay
            // (indexer retry, reorg rewind or RPC duplicate), so the order
            // transition and ledger entries must not run again.
            chainEvents.save(event);
            return toView(intent);
        }
        if (EVENT_ORDER_PAID.equals(command.eventType())) {
            applyOrderPaid(intent, event, command);
        } else if (EVENT_ORDER_REFUNDED.equals(command.eventType())) {
            applyOrderRefunded(intent, event, command);
        } else {
            event.markProcessed();
        }
        chainEvents.save(event);
        return toView(intents.save(intent));
    }

    /**
     * A payment log that was applied before a reorg must be replayed after the
     * reorg rollback, otherwise an intent that was rolled back to REORGED could
     * never be confirmed again on the canonical chain. Refund logs are excluded:
     * a refund is only ever applied from REFUND_PENDING.
     */
    private static boolean isReorgReplay(ChainEventCommand command, PaymentIntent intent) {
        return EVENT_ORDER_PAID.equals(command.eventType())
                && intent.getStatus() == PaymentStatus.REORGED;
    }

    private ChainEvent upsertEvent(ChainEventCommand command, byte[] orderKey) {
        return chainEvents.findByChainIdAndTxHashAndLogIndex(
                        command.chainId(), command.txHash(), command.logIndex())
                .map(existing -> {
                    existing.updateConfirmations(command.confirmations());
                    return existing;
                })
                .orElseGet(() -> chainEvents.save(ChainEvent.create(command.chainId(), command.blockNumber(),
                        command.blockHash(), command.txHash(), command.logIndex(), command.contractAddress(),
                        command.eventType(), orderKey, command.payload(), command.confirmations())));
    }

    @Override
    @Transactional
    public int refreshConfirmations(long chainId, long latestBlock) {
        List<PaymentIntent> pending = intents.findByChainIdAndStatusInAndBlockNumberIsNotNull(
                chainId, EnumSet.of(PaymentStatus.TX_SEEN, PaymentStatus.CONFIRMING));
        int confirmed = 0;
        for (PaymentIntent intent : pending) {
            long block = intent.getBlockNumber() == null ? latestBlock : intent.getBlockNumber();
            int confirmations = (int) Math.max(0, latestBlock - block + 1);
            if (confirmations >= requiredConfirmations()) {
                confirmIfPossible(intent, confirmations);
                confirmed++;
            } else {
                intent.refreshConfirmations(confirmations);
            }
            intents.save(intent);
        }
        for (ChainEvent event : chainEvents.findByChainIdAndProcessedAtIsNullAndBlockNumberGreaterThanEqual(
                chainId, 0)) {
            if (!EVENT_WITHDRAWN.equals(event.getEventType())) {
                continue;
            }
            int confirmations = (int) Math.max(0, latestBlock - event.getBlockNumber() + 1);
            event.updateConfirmations(confirmations);
            if (confirmations >= requiredConfirmations()) {
                confirmWithdrawal(event, new ChainEventCommand(chainId, event.getBlockNumber(),
                        event.getBlockHash(), event.getTxHash(), event.getLogIndex(),
                        event.getContractAddress(), event.getEventType(), null, event.getPayload(),
                        confirmations));
            }
            chainEvents.save(event);
        }
        return confirmed;
    }

    @Override
    @Transactional
    public int expireIntents(int limit) {
        if (limit < 1 || limit > 500) {
            throw new BizException(CommonErrorCode.VALIDATION_FAILED, "limit must be between 1 and 500");
        }
        List<PaymentIntent> expired = intents.findByStatusAndExpiresAtBefore(PaymentStatus.INITIATED, Instant.now());
        int count = 0;
        for (PaymentIntent intent : expired) {
            if (count >= limit) {
                break;
            }
            intent.expire();
            intents.save(intent);
            count++;
        }
        return count;
    }

    @Override
    @Transactional
    public int markReorgedFromBlock(long chainId, long fromBlock) {
        List<PaymentIntent> affected = intents.findByChainIdAndBlockNumberGreaterThanEqual(chainId, fromBlock);
        int count = 0;
        for (PaymentIntent intent : affected) {
            intent.markReorged();
            intents.save(intent);
            count++;
        }
        return count;
    }

    @Override
    @Transactional
    public int rollbackFromBlock(long chainId, long fromBlock) {
        List<ChainEvent> unprocessed = chainEvents
                .findByChainIdAndProcessedAtIsNullAndBlockNumberGreaterThanEqual(chainId, fromBlock);
        if (!unprocessed.isEmpty()) {
            chainEvents.deleteAll(unprocessed);
        }
        return markReorgedFromBlock(chainId, fromBlock);
    }

    @Override
    @Transactional
    public ReconReportView reconcile(LocalDate date) {
        if (date == null) {
            throw new BizException(PaymentErrorCode.PAYMENT_RECON_DATE_INVALID, "report date is required");
        }
        long chainId = properties.getChainId();
        Instant fromInclusive = date.atStartOfDay(ZoneOffset.UTC).toInstant();
        Instant toExclusive = date.plusDays(1).atStartOfDay(ZoneOffset.UTC).toInstant();
        // Day-scoped window: only intents confirmed on the configured chain inside
        // [date 00:00Z, date+1 00:00Z) are reported, never the full history.
        List<PaymentIntent> candidates = intents.findConfirmedBetween(chainId, fromInclusive, toExclusive);
        List<Map<String, Object>> details = new ArrayList<>();
        int total = 0;
        int confirmed = 0;
        for (PaymentIntent intent : candidates) {
            Instant confirmedAt = intent.getConfirmedAt();
            if (confirmedAt == null || confirmedAt.isBefore(fromInclusive) || !confirmedAt.isBefore(toExclusive)) {
                continue;
            }
            total++;
            if (!CONFIRMED_STATUSES.contains(intent.getStatus())) {
                continue;
            }
            confirmed++;
            String orderStatus = orderApi.getStatus(intent.getOrderId());
            if (orderStatus == null || !PAID_ORDER_STATUSES.contains(orderStatus)) {
                details.add(Map.of(
                        "orderNo", intent.getOrderNo(),
                        "intentStatus", intent.getStatus().name(),
                        "orderStatus", orderStatus == null ? "UNKNOWN" : orderStatus,
                        "txHash", intent.getTxHash() == null ? "" : intent.getTxHash()));
            }
        }
        ReconReport snapshot = ReconReport.create(date, chainId, total, confirmed, details);
        reconReports.upsert(snapshot);
        return reconReports.findByReportDateAndChainId(date, chainId)
                .map(PaymentService::toReconView)
                .orElseGet(() -> toReconView(snapshot));
    }

    private void applyOrderPaid(PaymentIntent intent, ChainEvent event, ChainEventCommand command) {
        requireSameChainAndRouter(intent, command);
        BigInteger expected = Money.usdt(intent.getAmountMinor())
                .toChainAmount(intent.getTokenDecimals());
        Object merchant = command.payload().get("merchant");
        if (merchant == null || !String.valueOf(merchant).equalsIgnoreCase(intent.getMerchantAddress())) {
            throw new BizException(PaymentErrorCode.PAYMENT_EVENT_INVALID,
                    "merchant does not match payment intent");
        }
        Object fee = command.payload().get("fee");
        if (fee != null) {
            BigInteger expectedFee = Money.usdt(Money.commission(intent.getAmountMinor(), intent.getFeeBps()))
                    .toChainAmount(intent.getTokenDecimals());
            if (new BigInteger(String.valueOf(fee)).compareTo(expectedFee) != 0) {
                throw new BizException(PaymentErrorCode.PAYMENT_AMOUNT_MISMATCH,
                        "fee does not match payment intent");
            }
        }
        BigInteger paid = payloadAmount(command.payload());
        String payer = String.valueOf(command.payload().getOrDefault("payer", ""));
        if (paid.compareTo(expected) < 0) {
            intent.underpaid(payer, command.confirmations());
            event.markProcessed();
            return;
        }
        intent.observe(payer, command.txHash(), command.blockNumber(), command.blockHash(), command.logIndex(),
                command.confirmations());
        if (command.confirmations() >= requiredConfirmations()) {
            confirmIfPossible(intent, command.confirmations());
        }
        event.markProcessed();
    }

    private void applyOrderRefunded(PaymentIntent intent, ChainEvent event, ChainEventCommand command) {
        requireSameChainAndRouter(intent, command);
        if (intent.getStatus() == PaymentStatus.REFUNDED) {
            // Replay of an already applied refund: keep order/ledger untouched.
            event.markProcessed();
            return;
        }
        if (intent.getStatus() != PaymentStatus.REFUND_PENDING) {
            throw new BizException(PaymentErrorCode.PAYMENT_EVENT_INVALID,
                    "refund event requires a REFUND_PENDING payment intent, was " + intent.getStatus());
        }
        requireMatchingPayer(intent, command);
        BigInteger expected = Money.usdt(intent.getAmountMinor())
                .toChainAmount(intent.getTokenDecimals());
        BigInteger refunded = payloadAmount(command.payload());
        if (refunded.compareTo(expected) != 0) {
            throw new BizException(PaymentErrorCode.PAYMENT_AMOUNT_MISMATCH,
                    "refund amount does not match payment intent");
        }
        intent.markRefunded(command.txHash());
        orderApi.markRefunded(intent.getOrderId(), command.txHash());
        settlementApi.syncOrder(intent.getOrderId());
        event.markProcessed();
    }

    /**
     * A chain event is only ever trusted for the intent it was created for: the
     * configured chain and the payment router contract must both match. Without
     * this a log emitted by any other contract/chain could settle a payment.
     */
    private void requireSameChainAndRouter(PaymentIntent intent, ChainEventCommand command) {
        if (command.chainId() != intent.getChainId()
                || command.contractAddress() == null
                || properties.getRouterAddress() == null
                || !command.contractAddress().equalsIgnoreCase(properties.getRouterAddress())) {
            throw new BizException(PaymentErrorCode.PAYMENT_EVENT_INVALID,
                    "chain or router does not match payment intent");
        }
    }

    /**
     * If the event carries a payer address it must be the address that funded the
     * intent, otherwise the refund would be accepted for a different payer.
     */
    private static void requireMatchingPayer(PaymentIntent intent, ChainEventCommand command) {
        Object payer = command.payload() == null ? null : command.payload().get("payer");
        if (payer == null) {
            return;
        }
        String value = String.valueOf(payer);
        if (value.isBlank() || intent.getPayerAddress() == null
                || !value.equalsIgnoreCase(intent.getPayerAddress())) {
            throw new BizException(PaymentErrorCode.PAYMENT_EVENT_INVALID,
                    "payer does not match payment intent");
        }
    }

    private void confirmIfPossible(PaymentIntent intent, int confirmations) {        boolean paid = orderApi.markPaid(intent.getOrderId(), intent.getTxHash());
        if (paid) {
            intent.confirm(intent.getPayerAddress(), confirmations);
            settlementApi.syncOrder(intent.getOrderId());
        } else {
            intent.latePayment(intent.getPayerAddress(), confirmations);
        }
    }

    private static BigInteger payloadAmount(Map<String, Object> payload) {
        Object value = payload == null ? null : payload.get("amount");
        if (value == null) {
            throw new BizException(PaymentErrorCode.PAYMENT_EVENT_INVALID, "event payload amount is missing");
        }
        try {
            return new BigInteger(String.valueOf(value));
        } catch (NumberFormatException ex) {
            throw new BizException(PaymentErrorCode.PAYMENT_EVENT_INVALID, "event payload amount is invalid");
        }
    }

    private static void validateEvent(ChainEventCommand command) {
        boolean needsOrderKey = command != null && !EVENT_WITHDRAWN.equals(command.eventType());
        if (command == null || command.chainId() <= 0 || command.blockNumber() < 0
                || command.txHash() == null || command.txHash().isBlank()
                || command.blockHash() == null || command.blockHash().isBlank()
                || command.eventType() == null || command.eventType().isBlank()
                || (needsOrderKey && (command.orderKey() == null || command.orderKey().isBlank()))) {
            throw new BizException(PaymentErrorCode.PAYMENT_EVENT_INVALID, "invalid chain event");
        }
        if (command.orderKey() == null || command.orderKey().isBlank()) {
            return;
        }
        try {
            byte[] key = Numeric.hexStringToByteArray(command.orderKey());
            if (key.length != 32) {
                throw new BizException(PaymentErrorCode.PAYMENT_EVENT_INVALID, "orderKey must be bytes32");
            }
        } catch (IllegalArgumentException ex) {
            throw new BizException(PaymentErrorCode.PAYMENT_EVENT_INVALID, "orderKey must be hex bytes32");
        }
    }

    private PaymentIntentView toView(PaymentIntent intent) {
        String chainAmount = Money.usdt(intent.getAmountMinor())
                .toChainAmount(intent.getTokenDecimals()).toString();
        long feeAmount = Money.commission(intent.getAmountMinor(), intent.getFeeBps());
        return new PaymentIntentView(intent.getId(), intent.getOrderNo(),
                Numeric.toHexString(intent.getOrderKey()), intent.getStatus().name(),
                intent.getChainId(), intent.getTokenAddress(), intent.getTokenDecimals(),
                properties.getRouterAddress(), intent.getMerchantAddress(), intent.getAmountMinor(),
                chainAmount, intent.getFeeBps(), feeAmount, intent.getExpiresAt(), intent.getTxHash(),
                intent.getBlockNumber(), intent.getConfirmations(), requiredConfirmations(),
                intent.getConfirmedAt(), intent.getRefundTxHash(), intent.getRefundedAt());
    }

    private int requiredConfirmations() {
        return Math.max(1, properties.getConfirmations());
    }

    private static ReconReportView toReconView(ReconReport report) {
        return new ReconReportView(report.getReportDate(), report.getChainId(), report.getTotalIntents(),
                report.getConfirmedIntents(), report.getMismatches(), report.getDetails(),
                report.getCreatedAt());
    }

    private static void validatePaging(int page, int size) {
        if (page < 1 || size < 1 || size > MAX_PAGE_SIZE) {
            throw new BizException(CommonErrorCode.VALIDATION_FAILED,
                    "page must be >= 1 and size must be between 1 and " + MAX_PAGE_SIZE);
        }
    }

    private static PaymentStatus parseStatus(String status) {
        if (status == null || status.isBlank()) {
            return null;
        }
        try {
            return PaymentStatus.valueOf(status.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException ex) {
            throw new BizException(CommonErrorCode.VALIDATION_FAILED, "unsupported payment status");
        }
    }

    private static byte[] newOrderKey(String orderNo) {
        byte[] salt = new byte[16];
        RANDOM.nextBytes(salt);
        String seed = orderNo + "|" + Numeric.toHexStringNoPrefix(salt);
        return Hash.sha3(seed.getBytes(StandardCharsets.UTF_8));
    }

    private static String requireOrderNo(String orderNo) {
        if (orderNo == null || orderNo.isBlank()) {
            throw new BizException(CommonErrorCode.VALIDATION_FAILED, "orderNo is required");
        }
        return orderNo.trim().toUpperCase(Locale.ROOT);
    }
}
