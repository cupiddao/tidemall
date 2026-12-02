package com.tidemall.payment.infra;

import com.tidemall.payment.domain.ChainEvent;
import com.tidemall.payment.domain.ChainEventRepository;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface JpaChainEventRepository extends JpaRepository<ChainEvent, Long>, ChainEventRepository {

    @Override
    Optional<ChainEvent> findByChainIdAndTxHashAndLogIndex(long chainId, String txHash, int logIndex);

    @Override
    List<ChainEvent> findByChainIdAndProcessedAtIsNullAndBlockNumberGreaterThan(long chainId, long blockNumber);

    @Override
    List<ChainEvent> findByChainIdAndProcessedAtIsNullAndBlockNumberGreaterThanEqual(long chainId, long blockNumber);
}
