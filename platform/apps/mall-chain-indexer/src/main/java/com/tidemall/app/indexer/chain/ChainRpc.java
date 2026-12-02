package com.tidemall.app.indexer.chain;

import java.util.List;
import java.util.Optional;

public interface ChainRpc {

    long latestBlockNumber();

    Optional<BlockRef> blockByNumber(long number);

    List<ChainLog> getLogs(long fromBlock, long toBlock, String address);

    record BlockRef(long number, String hash, long timestamp) {
    }

    record ChainLog(long blockNumber,
                    String blockHash,
                    String txHash,
                    int logIndex,
                    String address,
                    List<String> topics,
                    String data) {
    }
}
