package com.tidemall.app.indexer.chain;

import com.tidemall.payment.api.PaymentApi;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Optional;

@Component
@ConditionalOnProperty(prefix = "tidemall.chain", name = "enabled", havingValue = "true")
public class ChainIndexerJob {

    private static final Logger log = LoggerFactory.getLogger(ChainIndexerJob.class);

    private final ChainProperties properties;
    private final ChainRpc rpc;
    private final ChainLogDecoder decoder;
    private final IndexerCursorStore cursors;
    private final PaymentApi paymentApi;

    public ChainIndexerJob(ChainProperties properties, ChainRpc rpc, ChainLogDecoder decoder,
                           IndexerCursorStore cursors, PaymentApi paymentApi) {
        this.properties = properties;
        this.rpc = rpc;
        this.decoder = decoder;
        this.cursors = cursors;
        this.paymentApi = paymentApi;
    }

    @Scheduled(fixedDelayString = "${tidemall.chain.poll-interval-ms:3000}",
            initialDelayString = "${tidemall.chain.initial-delay-ms:5000}")
    public void poll() {
        try {
            pollOnce();
        } catch (RuntimeException ex) {
            log.error("chain indexer poll failed", ex);
        }
    }

    public int pollOnce() {
        long latest = rpc.latestBlockNumber();
        long chainId = properties.getChainId();
        IndexerCursorStore.Cursor cursor = cursors.find(chainId).orElseGet(() -> initialize(latest));
        cursor = handleReorg(cursor, latest);

        int observed = 0;
        long from = cursor.lastScannedBlock() + 1;
        Long failedAtBlock = null;
        if (from <= latest) {
            List<ChainRpc.ChainLog> logs = rpc.getLogs(from, latest, properties.getRouterAddress());
            for (ChainRpc.ChainLog chainLog : logs) {
                try {
                    if (applyLog(chainId, chainLog, latest)) {
                        observed++;
                    }
                } catch (RuntimeException ex) {
                    // Never step over an event we failed to apply: halting here keeps
                    // the event replayable next poll instead of losing it for good.
                    failedAtBlock = chainLog.blockNumber();
                    log.error("chain event failed at block {} tx={} log={}, cursor will not pass block {}",
                            chainLog.blockNumber(), chainLog.txHash(), chainLog.logIndex(),
                            chainLog.blockNumber() - 1, ex);
                    break;
                }
            }
            long scannedTo = failedAtBlock == null
                    ? latest
                    : Math.max(cursor.lastScannedBlock(), failedAtBlock - 1);
            String scannedHash = scannedTo == cursor.lastScannedBlock()
                    ? cursor.lastBlockHash()
                    : rpc.blockByNumber(scannedTo).map(ChainRpc.BlockRef::hash).orElse(null);
            cursors.save(chainId, scannedTo, scannedHash);
            if (failedAtBlock != null) {
                log.warn("chain indexer stopped at block {} (latest {}); retrying on next poll",
                        scannedTo, latest);
            }
        }
        paymentApi.refreshConfirmations(chainId, latest);
        return observed;
    }

    private boolean applyLog(long chainId, ChainRpc.ChainLog chainLog, long latest) {
        int confirmations = (int) Math.max(1, latest - chainLog.blockNumber() + 1);
        Optional<PaymentApi.ChainEventCommand> decoded = decoder.decode(chainId, chainLog, confirmations);
        if (decoded.isEmpty()) {
            return false;
        }
        PaymentApi.ChainEventCommand event = decoded.get();
        if ("Withdrawn".equals(event.eventType())) {
            paymentApi.recordWithdrawal(event);
        } else {
            paymentApi.ingestChainEvent(event);
        }
        return true;
    }

    private IndexerCursorStore.Cursor initialize(long latest) {
        long start = properties.getStartBlock() != null
                ? properties.getStartBlock()
                : Math.max(0, latest - properties.getReorgWindow());
        String hash = rpc.blockByNumber(start).map(ChainRpc.BlockRef::hash).orElse(null);
        cursors.save(properties.getChainId(), start, hash);
        log.info("initialized chain cursor at block {}", start);
        return new IndexerCursorStore.Cursor(start, hash);
    }

    private IndexerCursorStore.Cursor handleReorg(IndexerCursorStore.Cursor cursor, long latest) {
        boolean heightWentBack = latest < cursor.lastScannedBlock();
        boolean hashMismatch = false;
        if (!heightWentBack && cursor.lastBlockHash() != null) {
            String chainHash = rpc.blockByNumber(cursor.lastScannedBlock())
                    .map(ChainRpc.BlockRef::hash)
                    .orElse(null);
            hashMismatch = chainHash == null || !chainHash.equalsIgnoreCase(cursor.lastBlockHash());
        }
        if (!heightWentBack && !hashMismatch) {
            return cursor;
        }
        long rollbackTo = Math.max(0, Math.min(latest, cursor.lastScannedBlock() - properties.getReorgWindow()));
        int reverted = paymentApi.rollbackFromBlock(properties.getChainId(), rollbackTo + 1);
        String hash = rpc.blockByNumber(rollbackTo).map(ChainRpc.BlockRef::hash).orElse(null);
        cursors.save(properties.getChainId(), rollbackTo, hash);
        log.warn("chain reorg detected, rolled back to block {} ({} intents marked)", rollbackTo, reverted);
        return new IndexerCursorStore.Cursor(rollbackTo, hash);
    }
}
