package com.tidemall.settlement.app;

import com.tidemall.common.core.BizException;
import com.tidemall.merchant.api.MerchantApi;
import com.tidemall.order.api.OrderApi;
import com.tidemall.settlement.api.SettlementApi;
import com.tidemall.settlement.api.SettlementErrorCode;
import com.tidemall.settlement.domain.LedgerEntryRepository;
import com.tidemall.settlement.domain.Payout;
import com.tidemall.settlement.domain.PayoutRepository;
import com.tidemall.settlement.domain.PayoutStatus;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class PayoutCancellationTest {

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

    @BeforeEach
    void setUp() {
        service = new SettlementService(ledger, payouts, orderApi, merchantApi, new SettlementProperties());
    }

    @Test
    void cancelRequestedPayoutMarksItCancelled() {
        Payout payout = Payout.request("PO1", merchantId, "0xaddr", 10_000L);
        when(payouts.findByPayoutNo("PO1")).thenReturn(Optional.of(payout));
        when(payouts.save(any(Payout.class))).thenAnswer(inv -> inv.getArgument(0));

        SettlementApi.PayoutView view = service.cancelPayout("PO1", "merchant request");

        assertThat(payout.getStatus()).isEqualTo(PayoutStatus.CANCELLED);
        assertThat(view.status()).isEqualTo("CANCELLED");
        assertThat(view.payoutNo()).isEqualTo("PO1");
        assertThat(view.amountMinor()).isEqualTo(10_000L);
        verify(payouts).save(payout);
    }

    @Test
    void cancelSubmittedPayoutMarksItCancelled() {
        Payout payout = Payout.request("PO2", merchantId, "0xaddr", 10_000L);
        payout.submit("0xhash");
        when(payouts.findByPayoutNo("PO2")).thenReturn(Optional.of(payout));
        when(payouts.save(any(Payout.class))).thenAnswer(inv -> inv.getArgument(0));

        SettlementApi.PayoutView view = service.cancelPayout("PO2", null);

        assertThat(view.status()).isEqualTo("CANCELLED");
    }

    @Test
    void cancelIsIdempotentForAlreadyCancelledPayout() {
        Payout payout = Payout.request("PO3", merchantId, "0xaddr", 10_000L);
        payout.cancel();
        when(payouts.findByPayoutNo("PO3")).thenReturn(Optional.of(payout));

        SettlementApi.PayoutView view = service.cancelPayout("PO3", "retry");

        assertThat(view.status()).isEqualTo("CANCELLED");
        verify(payouts, never()).save(any(Payout.class));
    }

    @Test
    void cancelRejectsConfirmedPayout() {
        Payout payout = Payout.request("PO4", merchantId, "0xaddr", 10_000L);
        payout.confirm(97, "0xhash");
        when(payouts.findByPayoutNo("PO4")).thenReturn(Optional.of(payout));

        assertThatThrownBy(() -> service.cancelPayout("PO4", "too late"))
                .isInstanceOf(BizException.class)
                .extracting(ex -> ((BizException) ex).errorCode())
                .isEqualTo(SettlementErrorCode.SETTLEMENT_PAYOUT_STATE_INVALID);
        assertThat(payout.getStatus()).isEqualTo(PayoutStatus.CONFIRMED);
        verify(payouts, never()).save(any(Payout.class));
    }

    @Test
    void cancelRejectsUnknownPayout() {
        when(payouts.findByPayoutNo("PO9")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.cancelPayout("PO9", null))
                .isInstanceOf(BizException.class)
                .extracting(ex -> ((BizException) ex).errorCode())
                .isEqualTo(SettlementErrorCode.SETTLEMENT_PAYOUT_NOT_FOUND);
    }

    @Test
    void searchPayoutsAppliesCreatedTimeRange() {
        Instant from = Instant.parse("2026-11-01T00:00:00Z");
        Instant to = Instant.parse("2026-11-02T23:59:59Z");
        when(payouts.searchInRange(any(), any(), any(), any(), any()))
                .thenReturn(org.springframework.data.domain.Page.empty());

        var result = service.searchPayouts(merchantId, "submitted", from, to, 1, 20);

        assertThat(result.items()).isEmpty();
        verify(payouts).searchInRange(merchantId, PayoutStatus.SUBMITTED, from, to,
                org.springframework.data.domain.PageRequest.of(0, 20,
                        org.springframework.data.domain.Sort.by(
                                org.springframework.data.domain.Sort.Direction.DESC, "createdAt")));
    }

    @Test
    void searchPayoutsParsesStatusFilter() {
        when(payouts.search(any(), any(), any())).thenReturn(org.springframework.data.domain.Page.empty());

        var result = service.searchPayouts(merchantId, "submitted", 1, 20);

        assertThat(result.items()).isEmpty();
        org.mockito.Mockito.verify(payouts).search(merchantId, PayoutStatus.SUBMITTED,
                org.springframework.data.domain.PageRequest.of(0, 20,
                        org.springframework.data.domain.Sort.by(
                                org.springframework.data.domain.Sort.Direction.DESC, "createdAt")));
    }
}
