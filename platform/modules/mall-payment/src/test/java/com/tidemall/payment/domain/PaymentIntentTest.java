package com.tidemall.payment.domain;

import org.junit.jupiter.api.Test;

import com.tidemall.common.core.BizException;
import com.tidemall.payment.api.PaymentErrorCode;

import java.time.Instant;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class PaymentIntentTest {

    @Test
    void lifecycleFromInitiatedToConfirmed() {
        PaymentIntent intent = intent();
        assertThat(intent.getStatus()).isEqualTo(PaymentStatus.INITIATED);

        intent.observe("0xpayer", "0xabc", 100, "0xblock", 1, 1);
        assertThat(intent.getStatus()).isEqualTo(PaymentStatus.CONFIRMING);
        assertThat(intent.getConfirmations()).isEqualTo(1);

        intent.confirm("0xpayer", 3);
        assertThat(intent.getStatus()).isEqualTo(PaymentStatus.CONFIRMED);
        assertThat(intent.getConfirmedAt()).isNotNull();
    }

    @Test
    void zeroConfirmationIsTxSeen() {
        PaymentIntent intent = intent();
        intent.observe("0xpayer", "0xabc", 100, "0xblock", 1, 0);
        assertThat(intent.getStatus()).isEqualTo(PaymentStatus.TX_SEEN);
    }

    @Test
    void underpaidAndLatePaymentAreTerminal() {
        PaymentIntent underpaid = intent();
        underpaid.underpaid("0xpayer", 1);
        assertThat(underpaid.getStatus()).isEqualTo(PaymentStatus.UNDERPAID);
        assertThat(underpaid.getStatus().isTerminal()).isTrue();

        PaymentIntent late = intent();
        late.latePayment("0xpayer", 1);
        assertThat(late.getStatus()).isEqualTo(PaymentStatus.LATE_PAYMENT);
    }

    @Test
    void expireOnlyBeforePayment() {
        PaymentIntent intent = intent();
        intent.observe("0xpayer", "0xabc", 100, "0xblock", 1, 1);
        intent.expire();
        assertThat(intent.getStatus()).isEqualTo(PaymentStatus.CONFIRMING);

        PaymentIntent fresh = intent();
        fresh.expire();
        assertThat(fresh.getStatus()).isEqualTo(PaymentStatus.EXPIRED);
    }

    @Test
    void markRefundedRequiresRefundPending() {
        PaymentIntent expired = intent();
        expired.expire();
        assertThatThrownBy(() -> expired.markRefunded("0xdef"))
                .isInstanceOf(BizException.class)
                .extracting(ex -> ((BizException) ex).errorCode())
                .isEqualTo(PaymentErrorCode.PAYMENT_NOT_REFUNDABLE);
        assertThat(expired.getStatus()).isEqualTo(PaymentStatus.EXPIRED);
        assertThat(expired.getRefundTxHash()).isNull();

        PaymentIntent initiated = intent();
        assertThatThrownBy(() -> initiated.markRefunded("0xdef"))
                .isInstanceOf(BizException.class)
                .extracting(ex -> ((BizException) ex).errorCode())
                .isEqualTo(PaymentErrorCode.PAYMENT_NOT_REFUNDABLE);

        PaymentIntent confirmed = intent();
        confirmed.observe("0xpayer", "0xabc", 100, "0xblock", 1, 3);
        confirmed.confirm("0xpayer", 3);
        assertThatThrownBy(() -> confirmed.markRefunded("0xdef"))
                .isInstanceOf(BizException.class)
                .extracting(ex -> ((BizException) ex).errorCode())
                .isEqualTo(PaymentErrorCode.PAYMENT_NOT_REFUNDABLE);
    }

    @Test
    void markRefundedRejectsBlankTxHash() {
        PaymentIntent intent = intent();
        intent.observe("0xpayer", "0xabc", 100, "0xblock", 1, 3);
        intent.confirm("0xpayer", 3);
        intent.requestRefund();

        assertThatThrownBy(() -> intent.markRefunded(" "))
                .isInstanceOf(BizException.class)
                .extracting(ex -> ((BizException) ex).errorCode())
                .isEqualTo(PaymentErrorCode.PAYMENT_EVENT_INVALID);
        assertThat(intent.getStatus()).isEqualTo(PaymentStatus.REFUND_PENDING);
    }

    @Test
    void markRefundedIsIdempotentOnceRefunded() {
        PaymentIntent intent = intent();
        intent.observe("0xpayer", "0xabc", 100, "0xblock", 1, 3);
        intent.confirm("0xpayer", 3);
        intent.requestRefund();

        intent.markRefunded("0xdef");
        assertThat(intent.getStatus()).isEqualTo(PaymentStatus.REFUNDED);
        assertThat(intent.getRefundTxHash()).isEqualTo("0xdef");

        intent.markRefunded("0xother");
        assertThat(intent.getStatus()).isEqualTo(PaymentStatus.REFUNDED);
        assertThat(intent.getRefundTxHash()).isEqualTo("0xdef");
    }

    private static PaymentIntent intent() {
        return PaymentIntent.create(UUID.randomUUID(), "TM1", new byte[32], 97,
                "0x0000000000000000000000000000000000000001", 18, 100_000_000L, 500,
                "0x0000000000000000000000000000000000000002", Instant.now().plusSeconds(900));
    }
}
