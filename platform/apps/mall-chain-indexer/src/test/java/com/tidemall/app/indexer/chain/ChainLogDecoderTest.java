package com.tidemall.app.indexer.chain;

import com.tidemall.payment.api.PaymentApi;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class ChainLogDecoderTest {

    private final ChainLogDecoder decoder = new ChainLogDecoder();

    @Test
    void decodesOrderPaid() {
        String orderKey = "0x" + "11".repeat(32);
        String payer = "0x" + "0".repeat(24) + "aa".repeat(20);
        String merchant = "0x" + "0".repeat(24) + "bb".repeat(20);
        String data = word("100000000000000000000") + word("5000000000000000000");

        ChainRpc.ChainLog log = new ChainRpc.ChainLog(100, "0xblock", "0xtx", 3, "0xrouter",
                List.of(ChainLogDecoder.ORDER_PAID_TOPIC, orderKey, payer, merchant), data);

        PaymentApi.ChainEventCommand event = decoder.decode(97, log, 2).orElseThrow();

        assertThat(event.eventType()).isEqualTo("OrderPaid");
        assertThat(event.orderKey()).isEqualTo(orderKey);
        assertThat(event.blockNumber()).isEqualTo(100);
        assertThat(event.confirmations()).isEqualTo(2);
        assertThat(event.payload()).containsEntry("amount", "100000000000000000000")
                .containsEntry("fee", "5000000000000000000")
                .containsEntry("payer", "0x" + "aa".repeat(20))
                .containsEntry("merchant", "0x" + "bb".repeat(20));
    }

    @Test
    void decodesReleasedAndRefunded() {
        String orderKey = "0x" + "22".repeat(32);
        String merchant = "0x" + "0".repeat(24) + "cc".repeat(20);
        ChainRpc.ChainLog released = new ChainRpc.ChainLog(101, "0xb", "0xt", 1, "0xrouter",
                List.of(ChainLogDecoder.RELEASED_TOPIC, orderKey, merchant), word(10));
        ChainRpc.ChainLog refunded = new ChainRpc.ChainLog(102, "0xb2", "0xt2", 2, "0xrouter",
                List.of(ChainLogDecoder.ORDER_REFUNDED_TOPIC, orderKey, merchant), word(20));

        assertThat(decoder.decode(97, released, 3).orElseThrow().eventType()).isEqualTo("Released");
        assertThat(decoder.decode(97, refunded, 3).orElseThrow().eventType()).isEqualTo("OrderRefunded");
    }

    @Test
    void decodesWithdrawn() {
        String merchant = "0x" + "0".repeat(24) + "dd".repeat(20);
        String to = "0x" + "0".repeat(24) + "ee".repeat(20);
        ChainRpc.ChainLog log = new ChainRpc.ChainLog(200, "0xb3", "0xt3", 0, "0xrouter",
                List.of(ChainLogDecoder.WITHDRAWN_TOPIC, merchant, to), word("123000000000000000000"));

        PaymentApi.ChainEventCommand event = decoder.decode(97, log, 1).orElseThrow();

        assertThat(event.eventType()).isEqualTo("Withdrawn");
        assertThat(event.orderKey()).isNull();
        assertThat(event.payload()).containsEntry("merchant", "0x" + "dd".repeat(20))
                .containsEntry("to", "0x" + "ee".repeat(20))
                .containsEntry("amount", "123000000000000000000");
    }

    @Test
    void ignoresUnknownTopic() {
        ChainRpc.ChainLog log = new ChainRpc.ChainLog(1, "0xb", "0xt", 0, "0xrouter",
                List.of("0xdeadbeef"), "0x");
        assertThat(decoder.decode(97, log, 1)).isEmpty();
    }

    private static String word(long value) {
        return word(Long.toString(value));
    }

    private static String word(String value) {
        return String.format("%064x", new java.math.BigInteger(value));
    }
}
