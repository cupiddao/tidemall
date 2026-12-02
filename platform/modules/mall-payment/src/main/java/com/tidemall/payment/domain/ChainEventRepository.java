package com.tidemall.payment.domain;

import java.util.List;
import java.util.Optional;

public interface ChainEventRepository {

    Optional<ChainEvent> findByChainIdAndTxHashAndLogIndex(long chainId, String txHash, int logIndex);

    List<ChainEvent> findByChainIdAndProcessedAtIsNullAndBlockNumberGreaterThan(long chainId, long blockNumber);

    List<ChainEvent> findByChainIdAndProcessedAtIsNullAndBlockNumberGreaterThanEqual(long chainId, long blockNumber);

    void deleteAll(Iterable<? extends ChainEvent> events);

    ChainEvent save(ChainEvent event);
}
