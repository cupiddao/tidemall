package com.tidemall.payment.app;

import com.tidemall.common.core.BizException;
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
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;
import org.web3j.utils.Numeric;

import java.math.BigInteger;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class PaymentServiceTest {

    @Mock
    private PaymentIntentRepository intents;

    @Mock
    private ChainEventRepository chainEvents;

    @Mock
    private ReconReportRepository reconReports;

    @Mock
    private OrderApi orderApi;

    @Mock
    private MerchantApi merchantApi;

    @Mock
    private SettlementApi settlementApi;

    private PaymentProperties properties;
    private PaymentService service;

    private final UUID buyerId = UUID.randomUUID();
    private final UUID orderId = UUID.randomUUID();
    private final UUID merchantId = UUID.randomUUID();
    private final String orderNo = "TM1";
    private final String payout = "0x0000000000000000000000000000000000000002";

    @BeforeEach
    void setUp() {
        properties = new PaymentProperties();
        properties.setConfirmations(3);
        properties.setRouterAddress("0xrouter");
        service = new PaymentService(intents, chainEvents, reconReports, orderApi, merchantApi,
                settlementApi, properties);
    }

    @Test
    void createIntentSnapshotsOrderAndMerchant() {
        when(orderApi.getForPayment(orderNo)).thenReturn(order("AWAITING_PAYMENT"));
        when(intents.findByOrderId(orderId)).thenReturn(Optional.empty());
        when(merchantApi.get(merchantId)).thenReturn(merchant("ACTIVE"));
        when(intents.save(any(PaymentIntent.class))).thenAnswer(inv -> inv.getArgument(0));

        PaymentApi.PaymentIntentView view = service.createOrGet(buyerId, orderNo);

        assertThat(view.status()).isEqualTo("INITIATED");
        assertThat(view.amountMinor()).isEqualTo(100_000_000L);
        assertThat(view.chainAmount()).isEqualTo("100000000000000000000");
        assertThat(view.feeBps()).isEqualTo(500);
        assertThat(view.merchantAddress()).isEqualTo(payout);
        assertThat(view.orderKey()).startsWith("0x");
    }

    @Test
    void commissionChangeBlockedWhileOrderAwaitsPayment() {
        when(orderApi.hasAwaitingPaymentOrder(merchantId)).thenReturn(true);

        assertThatThrownBy(() -> service.requireCommissionChangeAllowed(merchantId, payout))
                .isInstanceOf(BizException.class)
                .extracting(ex -> ((BizException) ex).errorCode())
                .isEqualTo(PaymentErrorCode.PAYMENT_RATE_CHANGE_BLOCKED);
    }

    @Test
    void commissionChangeBlockedWhileIntentIsOpen() {
        when(intents.existsByMerchantAddressAndStatusIn(eq(payout), any())).thenReturn(true);

        assertThatThrownBy(() -> service.requireCommissionChangeAllowed(merchantId, payout))
                .isInstanceOf(BizException.class)
                .extracting(ex -> ((BizException) ex).errorCode())
                .isEqualTo(PaymentErrorCode.PAYMENT_RATE_CHANGE_BLOCKED);
    }

    @Test
    void createIntentIsIdempotentPerOrder() {
        PaymentIntent existing = existingIntent();
        when(orderApi.getForPayment(orderNo)).thenReturn(order("AWAITING_PAYMENT"));
        when(intents.findByOrderId(orderId)).thenReturn(Optional.of(existing));

        PaymentApi.PaymentIntentView view = service.createOrGet(buyerId, orderNo);

        assertThat(view.id()).isEqualTo(existing.getId());
        verify(merchantApi, org.mockito.Mockito.never()).get(any());
    }

    @Test
    void createIntentRejectedWhenPaymentPaused() {
        properties.setEnabled(false);
        PaymentService paused = new PaymentService(intents, chainEvents, reconReports, orderApi, merchantApi,
                settlementApi, properties);

        assertThatThrownBy(() -> paused.createOrGet(buyerId, orderNo))
                .isInstanceOf(BizException.class)
                .extracting(ex -> ((BizException) ex).errorCode())
                .isEqualTo(PaymentErrorCode.PAYMENT_UNAVAILABLE);
    }

    @Test
    void createIntentRejectsClosedOrder() {
        when(orderApi.getForPayment(orderNo)).thenReturn(order("CLOSED"));
        when(intents.findByOrderId(orderId)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.createOrGet(buyerId, orderNo))
                .isInstanceOf(BizException.class)
                .extracting(ex -> ((BizException) ex).errorCode())
                .isEqualTo(PaymentErrorCode.PAYMENT_ORDER_NOT_PAYABLE);
    }

    @Test
    void orderPaidBelowThresholdBecomesTxSeen() {
        PaymentIntent intent = existingIntent();
        when(chainEvents.findByChainIdAndTxHashAndLogIndex(97, "0xabc", 1)).thenReturn(Optional.empty());
        when(chainEvents.save(any(ChainEvent.class))).thenAnswer(inv -> inv.getArgument(0));
        when(intents.findByOrderKey(any(byte[].class))).thenReturn(Optional.of(intent));
        when(intents.save(any(PaymentIntent.class))).thenAnswer(inv -> inv.getArgument(0));

        PaymentApi.PaymentIntentView view = service.ingestChainEvent(event(intent, 1));

        assertThat(view.status()).isEqualTo("CONFIRMING");
        verify(orderApi, org.mockito.Mockito.never()).markPaid(any(), anyString());
    }

    @Test
    void orderPaidAtThresholdConfirmsAndMarksOrderPaid() {
        PaymentIntent intent = existingIntent();
        when(chainEvents.findByChainIdAndTxHashAndLogIndex(97, "0xabc", 1)).thenReturn(Optional.empty());
        when(chainEvents.save(any(ChainEvent.class))).thenAnswer(inv -> inv.getArgument(0));
        when(intents.findByOrderKey(any(byte[].class))).thenReturn(Optional.of(intent));
        when(intents.save(any(PaymentIntent.class))).thenAnswer(inv -> inv.getArgument(0));
        when(orderApi.markPaid(orderId, "0xabc")).thenReturn(true);

        PaymentApi.PaymentIntentView view = service.ingestChainEvent(event(intent, 3));

        assertThat(view.status()).isEqualTo("CONFIRMED");
        verify(orderApi).markPaid(orderId, "0xabc");
    }

    @Test
    void replayedPaidEventIsAppliedOnlyOnce() {
        PaymentIntent intent = existingIntent();
        intent.observe("0xpayer", "0xabc", 100, "0xblock", 1, 1);
        ChainEvent processed = paidEvent(intent);
        processed.markProcessed();
        when(chainEvents.findByChainIdAndTxHashAndLogIndex(97, "0xabc", 1)).thenReturn(Optional.of(processed));
        when(chainEvents.save(any(ChainEvent.class))).thenAnswer(inv -> inv.getArgument(0));
        when(intents.findByOrderKey(any(byte[].class))).thenReturn(Optional.of(intent));

        PaymentApi.PaymentIntentView view = service.ingestChainEvent(event(intent, 3));

        assertThat(view.status()).isEqualTo("CONFIRMING");
        verify(orderApi, never()).markPaid(any(), anyString());
        verify(settlementApi, never()).syncOrder(any());
    }

    @Test
    void processedPaidEventIsReplayedAfterReorg() {
        PaymentIntent intent = existingIntent();
        intent.markReorged();
        ChainEvent processed = paidEvent(intent);
        processed.markProcessed();
        when(chainEvents.findByChainIdAndTxHashAndLogIndex(97, "0xabc", 1)).thenReturn(Optional.of(processed));
        when(chainEvents.save(any(ChainEvent.class))).thenAnswer(inv -> inv.getArgument(0));
        when(intents.findByOrderKey(any(byte[].class))).thenReturn(Optional.of(intent));
        when(intents.save(any(PaymentIntent.class))).thenAnswer(inv -> inv.getArgument(0));
        when(orderApi.markPaid(orderId, "0xabc")).thenReturn(true);

        PaymentApi.PaymentIntentView view = service.ingestChainEvent(event(intent, 3));

        assertThat(view.status()).isEqualTo("CONFIRMED");
        verify(orderApi).markPaid(orderId, "0xabc");
    }

    private ChainEvent paidEvent(PaymentIntent intent) {
        BigInteger amount = BigInteger.valueOf(100_000_000L).multiply(BigInteger.TEN.pow(12));
        BigInteger fee = BigInteger.valueOf(5_000_000L).multiply(BigInteger.TEN.pow(12));
        return ChainEvent.create(97, 100, "0xblock", "0xabc", 1, "0xrouter", "OrderPaid",
                intent.getOrderKey(), Map.of("amount", amount.toString(), "fee", fee.toString(),
                        "payer", "0xpayer", "merchant", payout), 1);
    }

    @Test
    void underpaidEventIsRejected() {
        PaymentIntent intent = existingIntent();
        when(chainEvents.findByChainIdAndTxHashAndLogIndex(97, "0xabc", 1)).thenReturn(Optional.empty());
        when(chainEvents.save(any(ChainEvent.class))).thenAnswer(inv -> inv.getArgument(0));
        when(intents.findByOrderKey(any(byte[].class))).thenReturn(Optional.of(intent));
        when(intents.save(any(PaymentIntent.class))).thenAnswer(inv -> inv.getArgument(0));
        PaymentApi.ChainEventCommand underpaid = new PaymentApi.ChainEventCommand(97, 100, "0xblock", "0xabc",
                1, "0xrouter", "OrderPaid", Numeric.toHexString(intent.getOrderKey()),
                Map.of("amount", "1", "payer", "0xpayer", "merchant", payout), 3);

        PaymentApi.PaymentIntentView view = service.ingestChainEvent(underpaid);

        assertThat(view.status()).isEqualTo("UNDERPAID");
        verify(orderApi, org.mockito.Mockito.never()).markPaid(any(), anyString());
    }

    @Test
    void refreshConfirmationsConfirmsPendingIntent() {
        PaymentIntent intent = existingIntent();
        intent.observe("0xpayer", "0xabc", 100, "0xblock", 1, 1);
        when(intents.findByChainIdAndStatusInAndBlockNumberIsNotNull(eq(97L), any()))
                .thenReturn(List.of(intent));
        when(intents.save(any(PaymentIntent.class))).thenAnswer(inv -> inv.getArgument(0));
        when(orderApi.markPaid(orderId, "0xabc")).thenReturn(true);

        int confirmed = service.refreshConfirmations(97, 102);

        assertThat(confirmed).isEqualTo(1);
        assertThat(intent.getStatus()).isEqualTo(PaymentStatus.CONFIRMED);
    }

    @Test
    void reconcileReportsOrderStatusMismatch() {
        LocalDate date = LocalDate.of(2026, 11, 2);
        Instant from = Instant.parse("2026-11-02T00:00:00Z");
        Instant to = Instant.parse("2026-11-03T00:00:00Z");
        PaymentIntent intent = confirmedIntent(Instant.parse("2026-11-02T08:00:00Z"), PaymentStatus.CONFIRMED);
        when(intents.findConfirmedBetween(97, from, to)).thenReturn(List.of(intent));
        when(orderApi.getStatus(orderId)).thenReturn("CLOSED");
        when(reconReports.findByReportDateAndChainId(date, 97))
                .thenReturn(Optional.of(ReconReport.create(date, 97, 1, 1,
                        List.of(Map.of("orderNo", orderNo, "intentStatus", "CONFIRMED",
                                "orderStatus", "CLOSED", "txHash", "")))));

        PaymentApi.ReconReportView report = service.reconcile(date);

        assertThat(report.reportDate()).isEqualTo(date);
        assertThat(report.mismatches()).isEqualTo(1);
        assertThat(report.details().getFirst()).containsEntry("orderStatus", "CLOSED");
        ArgumentCaptor<ReconReport> captor = ArgumentCaptor.forClass(ReconReport.class);
        verify(reconReports).upsert(captor.capture());
        assertThat(captor.getValue().getMismatches()).isEqualTo(1);
        assertThat(captor.getValue().getTotalIntents()).isEqualTo(1);
    }

    @Test
    void reconcileOnlyCountsConfiguredChainWithinUtcDay() {
        LocalDate date = LocalDate.of(2026, 11, 2);
        properties.setChainId(97);
        Instant from = Instant.parse("2026-11-02T00:00:00Z");
        Instant to = Instant.parse("2026-11-03T00:00:00Z");
        PaymentIntent paid = confirmedIntent(Instant.parse("2026-11-02T12:00:00Z"), PaymentStatus.CONFIRMED);
        when(intents.findConfirmedBetween(97, from, to)).thenReturn(List.of(paid));
        when(orderApi.getStatus(orderId)).thenReturn("PAID");

        PaymentApi.ReconReportView report = service.reconcile(date);

        // half-open window [date 00:00Z, date+1 00:00Z) on the configured chain
        verify(intents).findConfirmedBetween(97, from, to);
        verify(intents, never()).findByStatus(any());
        verify(intents, never()).count();
        assertThat(report.totalIntents()).isEqualTo(1);
        assertThat(report.confirmedIntents()).isEqualTo(1);
        assertThat(report.chainId()).isEqualTo(97L);
    }

    @Test
    void reconcileExcludesHistoryAndCrossDayBoundaries() {
        LocalDate date = LocalDate.of(2026, 11, 2);
        Instant from = Instant.parse("2026-11-02T00:00:00Z");
        Instant to = Instant.parse("2026-11-03T00:00:00Z");
        PaymentIntent yesterday = confirmedIntent(Instant.parse("2026-11-01T23:59:59.999Z"),
                PaymentStatus.CONFIRMED);
        PaymentIntent dayStart = confirmedIntent(from, PaymentStatus.CONFIRMED);
        PaymentIntent dayEnd = confirmedIntent(Instant.parse("2026-11-02T23:59:59.999Z"),
                PaymentStatus.CONFIRMED);
        PaymentIntent nextDayStart = confirmedIntent(to, PaymentStatus.CONFIRMED);
        when(intents.findConfirmedBetween(97, from, to))
                .thenReturn(List.of(yesterday, dayStart, dayEnd, nextDayStart));
        when(orderApi.getStatus(any())).thenReturn("PAID");

        PaymentApi.ReconReportView report = service.reconcile(date);

        assertThat(report.totalIntents()).isEqualTo(2);
        assertThat(report.confirmedIntents()).isEqualTo(2);
        assertThat(report.mismatches()).isZero();
    }

    @Test
    void reconcileCountsRefundedIntentAsConfirmedButSkipsReorged() {
        LocalDate date = LocalDate.of(2026, 11, 2);
        Instant from = Instant.parse("2026-11-02T00:00:00Z");
        Instant to = Instant.parse("2026-11-03T00:00:00Z");
        PaymentIntent refunded = confirmedIntent(Instant.parse("2026-11-02T08:00:00Z"),
                PaymentStatus.REFUNDED);
        PaymentIntent reorged = confirmedIntent(Instant.parse("2026-11-02T09:00:00Z"),
                PaymentStatus.REORGED);
        when(intents.findConfirmedBetween(97, from, to)).thenReturn(List.of(refunded, reorged));
        when(orderApi.getStatus(any())).thenReturn("REFUNDED");

        PaymentApi.ReconReportView report = service.reconcile(date);

        assertThat(report.totalIntents()).isEqualTo(2);
        assertThat(report.confirmedIntents()).isEqualTo(1);
        assertThat(report.mismatches()).isZero();
    }

    @Test
    void reconcileRerunForSameDateUpsertsInsteadOfFailing() {
        LocalDate date = LocalDate.of(2026, 11, 2);
        Instant from = Instant.parse("2026-11-02T00:00:00Z");
        Instant to = Instant.parse("2026-11-03T00:00:00Z");
        PaymentIntent paid = confirmedIntent(Instant.parse("2026-11-02T08:00:00Z"), PaymentStatus.CONFIRMED);
        when(intents.findConfirmedBetween(97, from, to)).thenReturn(List.of(paid));
        when(orderApi.getStatus(orderId)).thenReturn("PAID");
        ReconReport persisted = ReconReport.create(date, 97, 1, 1, List.of());
        when(reconReports.findByReportDateAndChainId(date, 97)).thenReturn(Optional.of(persisted));

        PaymentApi.ReconReportView first = service.reconcile(date);
        PaymentApi.ReconReportView second = service.reconcile(date);

        assertThat(second.reportDate()).isEqualTo(first.reportDate());
        assertThat(second.chainId()).isEqualTo(first.chainId());
        assertThat(second.createdAt()).isEqualTo(first.createdAt());
        assertThat(second.totalIntents()).isEqualTo(1);
        assertThat(second.confirmedIntents()).isEqualTo(1);
        verify(reconReports, times(2)).upsert(any(ReconReport.class));
        verify(intents, times(2)).findConfirmedBetween(97, from, to);
    }

    @Test
    void reconcileReturnsStoredReportValuesAfterUpsert() {
        LocalDate date = LocalDate.of(2026, 11, 2);
        Instant from = Instant.parse("2026-11-02T00:00:00Z");
        Instant to = Instant.parse("2026-11-03T00:00:00Z");
        when(intents.findConfirmedBetween(97, from, to)).thenReturn(List.of());
        Instant firstRun = Instant.parse("2026-11-03T02:00:00Z");
        ReconReport stored = storedReport(date, firstRun, 4, 3);
        when(reconReports.findByReportDateAndChainId(date, 97)).thenReturn(Optional.of(stored));

        PaymentApi.ReconReportView report = service.reconcile(date);

        assertThat(report.totalIntents()).isEqualTo(4);
        assertThat(report.confirmedIntents()).isEqualTo(3);
        assertThat(report.createdAt()).isEqualTo(firstRun);
    }

    private PaymentIntent confirmedIntent(Instant confirmedAt, PaymentStatus status) {
        PaymentIntent intent = existingIntent();
        ReflectionTestUtils.setField(intent, "status", status);
        ReflectionTestUtils.setField(intent, "confirmedAt", confirmedAt);
        return intent;
    }

    private ReconReport storedReport(LocalDate date, Instant createdAt, int total, int confirmed) {
        ReconReport report = ReconReport.create(date, 97, total, confirmed, List.of());
        ReflectionTestUtils.setField(report, "createdAt", createdAt);
        return report;
    }

    @Test
    void prepareRefundReturnsChainInstruction() {
        PaymentIntent intent = existingIntent();
        intent.observe("0xpayer", "0xabc", 100, "0xblock", 1, 3);
        intent.confirm("0xpayer", 3);
        when(orderApi.getForPayment(orderNo)).thenReturn(order("REFUNDING"));
        when(intents.findByOrderId(orderId)).thenReturn(Optional.of(intent));
        when(intents.save(any(PaymentIntent.class))).thenAnswer(inv -> inv.getArgument(0));

        PaymentApi.RefundView view = service.prepareRefund(orderNo);

        assertThat(view.status()).isEqualTo("REFUND_PENDING");
        assertThat(view.chainAmount()).isEqualTo("100000000000000000000");
        assertThat(view.routerAddress()).isEqualTo(properties.getRouterAddress());
    }

    @Test
    void orderRefundedEventMarksOrderAndSettlement() {
        PaymentIntent intent = existingIntent();
        intent.observe("0xpayer", "0xabc", 100, "0xblock", 1, 3);
        intent.confirm("0xpayer", 3);
        intent.requestRefund();
        when(chainEvents.findByChainIdAndTxHashAndLogIndex(97, "0xdef", 0)).thenReturn(Optional.empty());
        when(chainEvents.save(any(ChainEvent.class))).thenAnswer(inv -> inv.getArgument(0));
        when(intents.findByOrderKey(any(byte[].class))).thenReturn(Optional.of(intent));
        when(intents.save(any(PaymentIntent.class))).thenAnswer(inv -> inv.getArgument(0));

        PaymentApi.PaymentIntentView view = service.ingestChainEvent(refundEvent(intent));

        assertThat(view.status()).isEqualTo("REFUNDED");
        assertThat(view.refundTxHash()).isEqualTo("0xdef");
        verify(orderApi).markRefunded(orderId, "0xdef");
        verify(settlementApi).syncOrder(orderId);
    }

    @Test
    void orderRefundedRejectedWhenChainDoesNotMatch() {
        PaymentIntent intent = refundPendingIntent();
        stubNewEvent(1, "0xdef", 0, intent);

        assertThatThrownBy(() -> service.ingestChainEvent(refundEvent(intent, 1, "0xrouter", "0xpayer")))
                .isInstanceOf(BizException.class)
                .extracting(ex -> ((BizException) ex).errorCode())
                .isEqualTo(PaymentErrorCode.PAYMENT_EVENT_INVALID);
        assertThat(intent.getStatus()).isEqualTo(PaymentStatus.REFUND_PENDING);
        verifyNoRefundSideEffects();
    }

    @Test
    void orderRefundedRejectedWhenRouterDoesNotMatch() {
        PaymentIntent intent = refundPendingIntent();
        stubNewEvent(97, "0xdef", 0, intent);

        assertThatThrownBy(() -> service.ingestChainEvent(refundEvent(intent, 97, "0xevil", "0xpayer")))
                .isInstanceOf(BizException.class)
                .extracting(ex -> ((BizException) ex).errorCode())
                .isEqualTo(PaymentErrorCode.PAYMENT_EVENT_INVALID);
        assertThat(intent.getStatus()).isEqualTo(PaymentStatus.REFUND_PENDING);
        verifyNoRefundSideEffects();
    }

    @Test
    void orderRefundedRejectedWhenPayerDoesNotMatch() {
        PaymentIntent intent = refundPendingIntent();
        stubNewEvent(97, "0xdef", 0, intent);

        assertThatThrownBy(() -> service.ingestChainEvent(refundEvent(intent, 97, "0xrouter", "0xintruder")))
                .isInstanceOf(BizException.class)
                .extracting(ex -> ((BizException) ex).errorCode())
                .isEqualTo(PaymentErrorCode.PAYMENT_EVENT_INVALID);
        assertThat(intent.getStatus()).isEqualTo(PaymentStatus.REFUND_PENDING);
        verifyNoRefundSideEffects();
    }

    @Test
    void orderRefundedRejectedForInitiatedIntent() {
        PaymentIntent intent = existingIntent();
        stubNewEvent(97, "0xdef", 0, intent);

        assertThatThrownBy(() -> service.ingestChainEvent(refundEvent(intent)))
                .isInstanceOf(BizException.class)
                .extracting(ex -> ((BizException) ex).errorCode())
                .isEqualTo(PaymentErrorCode.PAYMENT_EVENT_INVALID);
        assertThat(intent.getStatus()).isEqualTo(PaymentStatus.INITIATED);
        verifyNoRefundSideEffects();
    }

    @Test
    void orderRefundedRejectedForExpiredIntent() {
        PaymentIntent intent = existingIntent();
        intent.expire();
        stubNewEvent(97, "0xdef", 0, intent);

        assertThatThrownBy(() -> service.ingestChainEvent(refundEvent(intent)))
                .isInstanceOf(BizException.class)
                .extracting(ex -> ((BizException) ex).errorCode())
                .isEqualTo(PaymentErrorCode.PAYMENT_EVENT_INVALID);
        assertThat(intent.getStatus()).isEqualTo(PaymentStatus.EXPIRED);
        verifyNoRefundSideEffects();
    }

    @Test
    void orderRefundedRejectedWhenAmountDiffers() {
        PaymentIntent intent = refundPendingIntent();
        stubNewEvent(97, "0xdef", 0, intent);
        PaymentApi.ChainEventCommand shortRefund = new PaymentApi.ChainEventCommand(97, 110, "0xblock2", "0xdef",
                0, "0xrouter", "OrderRefunded", Numeric.toHexString(intent.getOrderKey()),
                Map.of("amount", "1", "payer", "0xpayer"), 3);

        assertThatThrownBy(() -> service.ingestChainEvent(shortRefund))
                .isInstanceOf(BizException.class)
                .extracting(ex -> ((BizException) ex).errorCode())
                .isEqualTo(PaymentErrorCode.PAYMENT_AMOUNT_MISMATCH);
        assertThat(intent.getStatus()).isEqualTo(PaymentStatus.REFUND_PENDING);
        verifyNoRefundSideEffects();
    }

    @Test
    void replayedRefundEventDoesNotRepeatSideEffects() {
        PaymentIntent intent = refundPendingIntent();
        ChainEvent processed = ChainEvent.create(97, 110, "0xblock2", "0xdef", 0, "0xrouter",
                "OrderRefunded", intent.getOrderKey(),
                Map.of("amount", chainAmount(), "payer", "0xpayer"), 3);
        processed.markProcessed();
        when(chainEvents.findByChainIdAndTxHashAndLogIndex(97, "0xdef", 0)).thenReturn(Optional.of(processed));
        when(chainEvents.save(any(ChainEvent.class))).thenAnswer(inv -> inv.getArgument(0));
        when(intents.findByOrderKey(any(byte[].class))).thenReturn(Optional.of(intent));

        PaymentApi.PaymentIntentView view = service.ingestChainEvent(refundEvent(intent));

        assertThat(view.status()).isEqualTo("REFUND_PENDING");
        verifyNoRefundSideEffects();
    }

    @Test
    void refundEventOnAlreadyRefundedIntentIsIdempotent() {
        PaymentIntent intent = refundPendingIntent();
        intent.markRefunded("0xprevious");
        stubNewEvent(97, "0xdef", 0, intent);
        when(intents.save(any(PaymentIntent.class))).thenAnswer(inv -> inv.getArgument(0));

        PaymentApi.PaymentIntentView view = service.ingestChainEvent(refundEvent(intent));

        assertThat(view.status()).isEqualTo("REFUNDED");
        assertThat(view.refundTxHash()).isEqualTo("0xprevious");
        verifyNoRefundSideEffects();
    }

    @Test
    void withdrawalEventConfirmsMerchantPayout() {
        when(chainEvents.findByChainIdAndTxHashAndLogIndex(97, "0xwithdraw", 0)).thenReturn(Optional.empty());
        when(chainEvents.save(any(ChainEvent.class))).thenAnswer(inv -> inv.getArgument(0));
        PaymentApi.ChainEventCommand command = new PaymentApi.ChainEventCommand(97, 200, "0xblock2",
                "0xwithdraw", 0, "0xrouter", "Withdrawn", null,
                Map.of("merchant", "0xmerchant", "to", "0xmerchant", "amount", "100000000000000000000"), 3);

        service.recordWithdrawal(command);

        verify(settlementApi).confirmWithdrawal(97, "0xmerchant", 100_000_000L, "0xwithdraw");
    }

    @Test
    void withdrawalWaitsForRequiredConfirmations() {
        when(chainEvents.findByChainIdAndTxHashAndLogIndex(97, "0xwithdraw", 0)).thenReturn(Optional.empty());
        when(chainEvents.save(any(ChainEvent.class))).thenAnswer(inv -> inv.getArgument(0));
        PaymentApi.ChainEventCommand command = new PaymentApi.ChainEventCommand(97, 200, "0xblock2",
                "0xwithdraw", 0, "0xrouter", "Withdrawn", null,
                Map.of("merchant", "0xmerchant", "to", "0xmerchant", "amount", "100000000000000000000"), 1);

        service.recordWithdrawal(command);
        verify(settlementApi, org.mockito.Mockito.never())
                .confirmWithdrawal(anyLong(), anyString(), anyLong(), anyString());

        org.mockito.ArgumentCaptor<ChainEvent> captor = org.mockito.ArgumentCaptor.forClass(ChainEvent.class);
        verify(chainEvents, org.mockito.Mockito.atLeastOnce()).save(captor.capture());
        ChainEvent saved = captor.getValue();
        when(chainEvents.findByChainIdAndProcessedAtIsNullAndBlockNumberGreaterThanEqual(97, 0))
                .thenReturn(List.of(saved));

        service.refreshConfirmations(97, 202);

        verify(settlementApi).confirmWithdrawal(97, "0xmerchant", 100_000_000L, "0xwithdraw");
        assertThat(saved.getProcessedAt()).isNotNull();
    }

    private PaymentApi.ChainEventCommand refundEvent(PaymentIntent intent) {
        return refundEvent(intent, 97, "0xrouter", "0xpayer");
    }

    private PaymentApi.ChainEventCommand refundEvent(PaymentIntent intent, long chainId, String router,
                                                     String payer) {
        return new PaymentApi.ChainEventCommand(chainId, 110, "0xblock2", "0xdef", 0,
                router, "OrderRefunded", Numeric.toHexString(intent.getOrderKey()),
                Map.of("amount", chainAmount(), "payer", payer), 3);
    }

    private String chainAmount() {
        return BigInteger.valueOf(100_000_000L).multiply(BigInteger.TEN.pow(12)).toString();
    }

    private PaymentIntent refundPendingIntent() {
        PaymentIntent intent = existingIntent();
        intent.observe("0xpayer", "0xabc", 100, "0xblock", 1, 3);
        intent.confirm("0xpayer", 3);
        intent.requestRefund();
        return intent;
    }

    private void stubNewEvent(long chainId, String txHash, int logIndex, PaymentIntent intent) {
        when(chainEvents.findByChainIdAndTxHashAndLogIndex(chainId, txHash, logIndex))
                .thenReturn(Optional.empty());
        when(chainEvents.save(any(ChainEvent.class))).thenAnswer(inv -> inv.getArgument(0));
        when(intents.findByOrderKey(any(byte[].class))).thenReturn(Optional.of(intent));
    }

    private void verifyNoRefundSideEffects() {
        verify(orderApi, never()).markRefunded(any(), anyString());
        verify(orderApi, never()).markPaid(any(), anyString());
        verify(settlementApi, never()).syncOrder(any());
        verify(settlementApi, never()).confirmWithdrawal(anyLong(), anyString(), anyLong(), anyString());
    }

    private OrderApi.PaymentOrder order(String status) {
        return new OrderApi.PaymentOrder(orderId, orderNo, buyerId, merchantId, status, 100_000_000L,
                "USDT", 500, Instant.now().plusSeconds(900));
    }

    private MerchantApi.MerchantView merchant(String status) {
        return new MerchantApi.MerchantView(merchantId, UUID.randomUUID(), "商户", "shop", "COMPANY",
                status, 500, payout, null, null, null, null, null);
    }

    private PaymentIntent existingIntent() {
        return PaymentIntent.create(orderId, orderNo, new byte[32], 97,
                properties.getTokenAddress(), 18, 100_000_000L, 500, payout, Instant.now().plusSeconds(900));
    }

    private PaymentApi.ChainEventCommand event(PaymentIntent intent, int confirmations) {
        BigInteger amount = BigInteger.valueOf(100_000_000L).multiply(BigInteger.TEN.pow(12));
        BigInteger fee = BigInteger.valueOf(5_000_000L).multiply(BigInteger.TEN.pow(12));
        return new PaymentApi.ChainEventCommand(97, 100, "0xblock", "0xabc", 1,
                "0xrouter", "OrderPaid", Numeric.toHexString(intent.getOrderKey()),
                Map.of("amount", amount.toString(), "fee", fee.toString(), "payer", "0xpayer",
                        "merchant", payout), confirmations);
    }
}
