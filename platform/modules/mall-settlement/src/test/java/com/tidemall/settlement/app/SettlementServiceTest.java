package com.tidemall.settlement.app;

import com.tidemall.merchant.api.MerchantApi;
import com.tidemall.order.api.OrderApi;
import com.tidemall.settlement.api.SettlementApi;
import com.tidemall.settlement.domain.LedgerEntry;
import com.tidemall.settlement.domain.LedgerEntryRepository;
import com.tidemall.settlement.domain.LedgerEntryType;
import com.tidemall.settlement.domain.LedgerStatus;
import com.tidemall.settlement.domain.Payout;
import com.tidemall.settlement.domain.PayoutRepository;
import com.tidemall.settlement.domain.PayoutStatus;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class SettlementServiceTest {

    @Mock
    private LedgerEntryRepository ledger;

    @Mock
    private PayoutRepository payouts;

    @Mock
    private OrderApi orderApi;

    @Mock
    private MerchantApi merchantApi;

    private SettlementService service;
    private final UUID merchantId = UUID.randomUUID();
    private final UUID orderId = UUID.randomUUID();

    @BeforeEach
    void setUp() {
        SettlementProperties properties = new SettlementProperties();
        properties.setChainId(97);
        properties.setRouterAddress("0xrouter");
        service = new SettlementService(ledger, payouts, orderApi, merchantApi, properties);
    }

    @Test
    void paidOrderCreatesPendingSaleAndCommission() {
        when(orderApi.getSettlementOrder(orderId)).thenReturn(order("PAID"));
        when(ledger.findByOrderIdAndEntryType(orderId, LedgerEntryType.SALE)).thenReturn(Optional.empty());
        when(ledger.findByOrderIdAndEntryType(orderId, LedgerEntryType.COMMISSION)).thenReturn(Optional.empty());
        when(ledger.save(any(LedgerEntry.class))).thenAnswer(inv -> inv.getArgument(0));

        service.syncOrder(orderId);

        ArgumentCaptor<LedgerEntry> captor = ArgumentCaptor.forClass(LedgerEntry.class);
        verify(ledger, atLeastOnce()).save(captor.capture());
        assertThat(captor.getAllValues())
                .extracting(LedgerEntry::getEntryType, LedgerEntry::getAmountMinor, LedgerEntry::getStatus)
                .containsExactlyInAnyOrder(
                        org.assertj.core.groups.Tuple.tuple(LedgerEntryType.SALE, 100_000L, LedgerStatus.PENDING),
                        org.assertj.core.groups.Tuple.tuple(LedgerEntryType.COMMISSION, -5_000L, LedgerStatus.PENDING));
    }

    @Test
    void completedOrderReleasesLedger() {
        LedgerEntry sale = LedgerEntry.orderEntry(merchantId, orderId, LedgerEntryType.SALE, 100_000L);
        LedgerEntry commission = LedgerEntry.orderEntry(merchantId, orderId, LedgerEntryType.COMMISSION, -5_000L);
        when(orderApi.getSettlementOrder(orderId)).thenReturn(order("COMPLETED"));
        when(ledger.findByOrderIdAndEntryType(orderId, LedgerEntryType.SALE)).thenReturn(Optional.of(sale));
        when(ledger.findByOrderIdAndEntryType(orderId, LedgerEntryType.COMMISSION)).thenReturn(Optional.of(commission));
        when(ledger.save(any(LedgerEntry.class))).thenAnswer(inv -> inv.getArgument(0));

        service.syncOrder(orderId);

        assertThat(sale.getStatus()).isEqualTo(LedgerStatus.AVAILABLE);
        assertThat(commission.getStatus()).isEqualTo(LedgerStatus.AVAILABLE);
    }

    @Test
    void refundedOrderReversesLedger() {
        LedgerEntry sale = LedgerEntry.orderEntry(merchantId, orderId, LedgerEntryType.SALE, 100_000L);
        LedgerEntry commission = LedgerEntry.orderEntry(merchantId, orderId, LedgerEntryType.COMMISSION, -5_000L);
        when(orderApi.getSettlementOrder(orderId)).thenReturn(order("REFUNDED"));
        when(ledger.findByOrderIdAndEntryType(orderId, LedgerEntryType.SALE)).thenReturn(Optional.of(sale));
        when(ledger.findByOrderIdAndEntryType(orderId, LedgerEntryType.COMMISSION)).thenReturn(Optional.of(commission));
        when(ledger.save(any(LedgerEntry.class))).thenAnswer(inv -> inv.getArgument(0));

        service.syncOrder(orderId);

        assertThat(sale.getStatus()).isEqualTo(LedgerStatus.REVERSED);
        assertThat(commission.getStatus()).isEqualTo(LedgerStatus.REVERSED);
    }

    @Test
    void balanceSubtractsPaidOutAndReserved() {
        when(orderApi.listSettlementOrders(merchantId)).thenReturn(List.of());
        when(merchantApi.get(merchantId)).thenReturn(merchant());
        when(ledger.sumAmountByMerchantIdAndStatusIn(merchantId, java.util.EnumSet.of(LedgerStatus.AVAILABLE)))
                .thenReturn(100_000L);
        when(ledger.sumAmountByMerchantIdAndStatusIn(merchantId, java.util.EnumSet.of(LedgerStatus.PENDING)))
                .thenReturn(10_000L);
        when(ledger.sumAmountByMerchantIdAndEntryTypeAndStatus(merchantId, LedgerEntryType.PAYOUT,
                LedgerStatus.PAID)).thenReturn(-20_000L);
        when(payouts.sumAmountByMerchantIdAndStatusIn(merchantId, java.util.EnumSet.of(
                PayoutStatus.REQUESTED, PayoutStatus.SUBMITTED))).thenReturn(30_000L);

        SettlementApi.BalanceView balance = service.balance(merchantId);

        assertThat(balance.pendingMinor()).isEqualTo(10_000L);
        assertThat(balance.availableMinor()).isEqualTo(80_000L);
        assertThat(balance.reservedMinor()).isEqualTo(30_000L);
        assertThat(balance.withdrawableMinor()).isEqualTo(50_000L);
        assertThat(balance.paidOutMinor()).isEqualTo(20_000L);
    }

    @Test
    void requestPayoutUsesWithdrawableBalance() {
        when(orderApi.listSettlementOrders(merchantId)).thenReturn(List.of());
        when(merchantApi.get(merchantId)).thenReturn(merchant());
        when(ledger.sumAmountByMerchantIdAndStatusIn(merchantId, java.util.EnumSet.of(LedgerStatus.AVAILABLE)))
                .thenReturn(100_000L);
        when(ledger.sumAmountByMerchantIdAndStatusIn(merchantId, java.util.EnumSet.of(LedgerStatus.PENDING)))
                .thenReturn(0L);
        when(ledger.sumAmountByMerchantIdAndEntryTypeAndStatus(merchantId, LedgerEntryType.PAYOUT,
                LedgerStatus.PAID)).thenReturn(0L);
        when(payouts.sumAmountByMerchantIdAndStatusIn(any(), anyCollection())).thenReturn(0L);
        when(payouts.save(any(Payout.class))).thenAnswer(inv -> inv.getArgument(0));

        SettlementApi.PayoutView view = service.requestPayout(merchantId, 100_000L);

        assertThat(view.status()).isEqualTo("REQUESTED");
        assertThat(view.amountMinor()).isEqualTo(100_000L);
    }

    @Test
    void withdrawalConfirmationBackfillsPayoutAndLedger() {
        Payout payout = Payout.request("PO1", merchantId, "0xmerchant", 90_000L);
        when(payouts.findFirstByPayoutAddressIgnoreCaseAndStatusInAndAmountMinorOrderByCreatedAtAsc(
                "0xmerchant", java.util.EnumSet.of(PayoutStatus.REQUESTED, PayoutStatus.SUBMITTED), 90_000L))
                .thenReturn(Optional.of(payout));
        when(payouts.save(any(Payout.class))).thenAnswer(inv -> inv.getArgument(0));
        when(ledger.save(any(LedgerEntry.class))).thenAnswer(inv -> inv.getArgument(0));

        SettlementApi.PayoutView view = service.confirmWithdrawal(97, "0xmerchant", 90_000L, "0xtx");

        assertThat(view.status()).isEqualTo("CONFIRMED");
        assertThat(payout.getTxHash()).isEqualTo("0xtx");
        ArgumentCaptor<LedgerEntry> captor = ArgumentCaptor.forClass(LedgerEntry.class);
        verify(ledger).save(captor.capture());
        assertThat(captor.getValue().getEntryType()).isEqualTo(LedgerEntryType.PAYOUT);
        assertThat(captor.getValue().getAmountMinor()).isEqualTo(-90_000L);
    }

    private OrderApi.SettlementOrder order(String status) {
        return new OrderApi.SettlementOrder(orderId, "TM1", merchantId, status, 100_000L, 5_000L,
                Instant.now(), "COMPLETED".equals(status) ? Instant.now() : null);
    }

    private MerchantApi.MerchantView merchant() {
        return new MerchantApi.MerchantView(merchantId, UUID.randomUUID(), "测试商户", "test", "COMPANY",
                "ACTIVE", 500, "0xmerchant", null, null, null, Instant.now(), Instant.now());
    }
}
