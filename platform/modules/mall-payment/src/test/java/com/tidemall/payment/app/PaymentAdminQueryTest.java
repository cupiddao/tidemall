package com.tidemall.payment.app;

import com.tidemall.common.core.BizException;
import com.tidemall.merchant.api.MerchantApi;
import com.tidemall.order.api.OrderApi;
import com.tidemall.payment.api.PaymentErrorCode;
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
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class PaymentAdminQueryTest {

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

    private PaymentService service;

    @BeforeEach
    void setUp() {
        PaymentProperties properties = new PaymentProperties();
        properties.setChainId(97);
        properties.setRouterAddress("0xrouter");
        service = new PaymentService(intents, chainEvents, reconReports, orderApi, merchantApi,
                settlementApi, properties);
    }

    @Test
    void searchIntentsNormalizesOrderNoAndPaginates() {
        PaymentIntent intent = PaymentIntent.create(UUID.randomUUID(), "TM100", new byte[32], 97,
                "0xtoken", 6, 50_000L, 500, "0xmerchant", Instant.now().plusSeconds(900));
        when(intents.search(eq("TM100"), eq(PaymentStatus.CONFIRMED), any()))
                .thenReturn(new PageImpl<>(List.of(intent), PageRequest.of(0, 20), 1));

        var result = service.searchIntents("confirmed", " tm100 ", 1, 20);

        assertThat(result.items()).singleElement().satisfies(view -> {
            assertThat(view.orderNo()).isEqualTo("TM100");
            assertThat(view.amountMinor()).isEqualTo(50_000L);
            assertThat(view.status()).isEqualTo("INITIATED");
            assertThat(view.chainId()).isEqualTo(97L);
        });
        assertThat(result.page()).isEqualTo(1);
        assertThat(result.size()).isEqualTo(20);
        assertThat(result.total()).isEqualTo(1);
        assertThat(result.hasNext()).isFalse();
    }

    @Test
    void searchIntentsAppliesCreatedTimeRange() {
        Instant from = Instant.parse("2026-11-01T00:00:00Z");
        Instant to = Instant.parse("2026-11-02T23:59:59Z");
        when(intents.searchInRange(eq("TM100"), eq(PaymentStatus.CONFIRMED), eq(from), eq(to), any()))
                .thenReturn(new PageImpl<>(List.of(), PageRequest.of(0, 20), 0));

        var result = service.searchIntents("confirmed", " tm100 ", from, to, 1, 20);

        assertThat(result.total()).isZero();
    }

    @Test
    void searchIntentsRejectsReversedTimeRange() {
        Instant from = Instant.parse("2026-11-02T00:00:00Z");
        Instant to = Instant.parse("2026-11-01T00:00:00Z");

        assertThatThrownBy(() -> service.searchIntents(null, null, from, to, 1, 20))
                .isInstanceOf(BizException.class)
                .extracting(ex -> ((BizException) ex).errorCode())
                .isEqualTo(PaymentErrorCode.PAYMENT_RECON_DATE_INVALID);
        verifyNoInteractions(intents);
    }

    @Test
    void searchIntentsRejectsUnknownStatus() {
        assertThatThrownBy(() -> service.searchIntents("NOT_A_STATUS", null, 1, 20))
                .isInstanceOf(BizException.class)
                .extracting(ex -> ((BizException) ex).errorCode())
                .isEqualTo(com.tidemall.common.core.CommonErrorCode.VALIDATION_FAILED);
        verifyNoInteractions(intents);
    }

    @Test
    void listReconReportsReturnsPagedReports() {
        LocalDate from = LocalDate.of(2026, 11, 1);
        LocalDate to = LocalDate.of(2026, 11, 2);
        ReconReport report = ReconReport.create(to, 97, 12, 11,
                List.of(Map.of("orderNo", "TM1", "orderStatus", "CLOSED")));
        when(reconReports.findByReportDateBetween(eq(from), eq(to), any()))
                .thenReturn(new PageImpl<>(List.of(report), PageRequest.of(0, 20), 1));

        var result = service.listReconReports(from, to, 1, 20);

        assertThat(result.items()).singleElement().satisfies(view -> {
            assertThat(view.reportDate()).isEqualTo(to);
            assertThat(view.chainId()).isEqualTo(97L);
            assertThat(view.totalIntents()).isEqualTo(12);
            assertThat(view.confirmedIntents()).isEqualTo(11);
            assertThat(view.mismatches()).isEqualTo(1);
        });
        assertThat(result.total()).isEqualTo(1);
    }

    @Test
    void listReconReportsRejectsRangeLongerThanNinetyDays() {
        LocalDate from = LocalDate.of(2026, 1, 1);
        LocalDate to = from.plusDays(91);

        assertThatThrownBy(() -> service.listReconReports(from, to, 1, 20))
                .isInstanceOf(BizException.class)
                .extracting(ex -> ((BizException) ex).errorCode())
                .isEqualTo(PaymentErrorCode.PAYMENT_RECON_DATE_INVALID);
        verifyNoInteractions(reconReports);
    }
}
