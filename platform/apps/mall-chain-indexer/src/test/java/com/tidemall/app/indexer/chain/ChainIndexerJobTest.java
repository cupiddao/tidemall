package com.tidemall.app.indexer.chain;

import com.tidemall.payment.api.PaymentApi;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ChainIndexerJobTest {

    @Mock
    private ChainRpc rpc;

    @Mock
    private IndexerCursorStore cursors;

    @Mock
    private PaymentApi paymentApi;

    private ChainProperties properties;
    private ChainIndexerJob job;

    @BeforeEach
    void setUp() {
        properties = new ChainProperties();
        properties.setChainId(97);
        properties.setRouterAddress("0xrouter");
        properties.setConfirmations(3);
        properties.setReorgWindow(64);
        job = new ChainIndexerJob(properties, rpc, new ChainLogDecoder(), cursors, paymentApi);
    }

    @Test
    void scansNewBlockAndIngestsOrderPaid() {
        when(rpc.latestBlockNumber()).thenReturn(10L);
        when(cursors.find(97)).thenReturn(Optional.of(new IndexerCursorStore.Cursor(9, "0xold")));
        when(rpc.blockByNumber(9)).thenReturn(Optional.of(new ChainRpc.BlockRef(9, "0xold", 1)));
        when(rpc.blockByNumber(10)).thenReturn(Optional.of(new ChainRpc.BlockRef(10, "0xnew", 2)));
        when(rpc.getLogs(10, 10, "0xrouter")).thenReturn(List.of(orderPaidLog(10, "0xtx10")));
        when(paymentApi.ingestChainEvent(any())).thenAnswer(inv -> null);

        int observed = job.pollOnce();

        assertThat(observed).isEqualTo(1);
        verify(paymentApi).ingestChainEvent(any(PaymentApi.ChainEventCommand.class));
        verify(paymentApi).refreshConfirmations(97, 10);
        verify(cursors).save(97, 10, "0xnew");
    }

    @Test
    void failedEventStopsCursorBeforeItsBlock() {
        when(rpc.latestBlockNumber()).thenReturn(12L);
        when(cursors.find(97)).thenReturn(Optional.of(new IndexerCursorStore.Cursor(9, "0xblock9")));
        when(rpc.blockByNumber(9)).thenReturn(Optional.of(new ChainRpc.BlockRef(9, "0xblock9", 1)));
        when(rpc.blockByNumber(10)).thenReturn(Optional.of(new ChainRpc.BlockRef(10, "0xblock10", 2)));
        when(rpc.getLogs(10, 12, "0xrouter"))
                .thenReturn(List.of(orderPaidLog(10, "0xtx10"), orderPaidLog(11, "0xtx11")));
        when(paymentApi.ingestChainEvent(any())).thenAnswer(inv -> {
            PaymentApi.ChainEventCommand command = inv.getArgument(0);
            if (command.blockNumber() == 11) {
                throw new IllegalStateException("database down");
            }
            return null;
        });

        int observed = job.pollOnce();

        // the log at block 11 was not applied, so the block itself may not be skipped
        assertThat(observed).isEqualTo(1);
        verify(cursors).save(97, 10, "0xblock10");
        verify(cursors, never()).save(eq(97), eq(11L), any());
        verify(cursors, never()).save(eq(97), eq(12L), any());
        // later events of the same round must not jump over the failed one
        verify(paymentApi, times(2)).ingestChainEvent(any(PaymentApi.ChainEventCommand.class));
        verify(paymentApi).refreshConfirmations(97, 12);
    }

    @Test
    void failedEventIsRetriedOnNextPoll() {
        when(rpc.latestBlockNumber()).thenReturn(12L);
        when(cursors.find(97)).thenReturn(
                Optional.of(new IndexerCursorStore.Cursor(9, "0xblock9")),
                Optional.of(new IndexerCursorStore.Cursor(10, "0xblock10")));
        when(rpc.blockByNumber(9)).thenReturn(Optional.of(new ChainRpc.BlockRef(9, "0xblock9", 1)));
        when(rpc.blockByNumber(10)).thenReturn(Optional.of(new ChainRpc.BlockRef(10, "0xblock10", 2)));
        when(rpc.blockByNumber(12)).thenReturn(Optional.of(new ChainRpc.BlockRef(12, "0xblock12", 4)));
        when(rpc.getLogs(10, 12, "0xrouter"))
                .thenReturn(List.of(orderPaidLog(10, "0xtx10"), orderPaidLog(11, "0xtx11")));
        when(rpc.getLogs(11, 12, "0xrouter")).thenReturn(List.of(orderPaidLog(11, "0xtx11")));
        AtomicInteger failures = new AtomicInteger();
        when(paymentApi.ingestChainEvent(any())).thenAnswer(inv -> {
            PaymentApi.ChainEventCommand command = inv.getArgument(0);
            if (command.blockNumber() == 11 && failures.getAndIncrement() == 0) {
                throw new IllegalStateException("transient failure");
            }
            return null;
        });

        int first = job.pollOnce();
        int second = job.pollOnce();

        assertThat(first).isEqualTo(1);
        assertThat(second).isEqualTo(1);
        verify(cursors).save(97, 10, "0xblock10");
        verify(cursors).save(97, 12, "0xblock12");
        verify(paymentApi, times(3)).ingestChainEvent(any(PaymentApi.ChainEventCommand.class));
    }

    @Test
    void malformedEventHaltsInsteadOfBeingDropped() {
        when(rpc.latestBlockNumber()).thenReturn(12L);
        when(cursors.find(97)).thenReturn(Optional.of(new IndexerCursorStore.Cursor(9, "0xblock9")));
        when(rpc.blockByNumber(9)).thenReturn(Optional.of(new ChainRpc.BlockRef(9, "0xblock9", 1)));
        // OrderPaid topic without the required indexed arguments: undecodable, must not be skipped
        when(rpc.getLogs(10, 12, "0xrouter")).thenReturn(List.of(new ChainRpc.ChainLog(10, "0xblock10",
                "0xtx10", 0, "0xrouter", List.of(ChainLogDecoder.ORDER_PAID_TOPIC), "0x")));

        int observed = job.pollOnce();

        assertThat(observed).isZero();
        verify(paymentApi, never()).ingestChainEvent(any());
        verify(cursors).save(97, 9, "0xblock9");
        verify(cursors, never()).save(eq(97), eq(12L), any());
    }

    @Test
    void detectsReorgAndRollsBackCursor() {
        when(rpc.latestBlockNumber()).thenReturn(10L);
        when(cursors.find(97)).thenReturn(Optional.of(new IndexerCursorStore.Cursor(10, "0xold")));
        when(rpc.blockByNumber(10)).thenReturn(Optional.of(new ChainRpc.BlockRef(10, "0xdifferent", 2)));
        when(rpc.blockByNumber(0)).thenReturn(Optional.of(new ChainRpc.BlockRef(0, "0xgenesis", 0)));
        when(paymentApi.rollbackFromBlock(97, 1)).thenReturn(1);

        job.pollOnce();

        verify(paymentApi).rollbackFromBlock(97, 1);
        verify(cursors).save(97, 0, "0xgenesis");
    }

    private static ChainRpc.ChainLog orderPaidLog(long block, String txHash) {
        String orderKey = "0x" + "11".repeat(32);
        String addressTopic = "0x" + "0".repeat(24) + "aa".repeat(20);
        String data = String.format("%064x", 100L) + String.format("%064x", 5L);
        return new ChainRpc.ChainLog(block, "0xblock" + block, txHash, 0, "0xrouter",
                List.of(ChainLogDecoder.ORDER_PAID_TOPIC, orderKey, addressTopic, addressTopic), data);
    }
}
