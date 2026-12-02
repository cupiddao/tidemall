package com.tidemall.app.indexer.chain;

import jakarta.annotation.PreDestroy;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;
import org.web3j.protocol.Web3j;
import org.web3j.protocol.core.DefaultBlockParameter;
import org.web3j.protocol.core.methods.response.EthBlock;
import org.web3j.protocol.core.methods.response.EthLog;
import org.web3j.protocol.http.HttpService;

import java.math.BigInteger;
import java.util.List;
import java.util.Optional;

@Component
@ConditionalOnProperty(prefix = "tidemall.chain", name = "enabled", havingValue = "true")
public class Web3jChainRpc implements ChainRpc {

    private final Web3j web3j;

    public Web3jChainRpc(ChainProperties properties) {
        if (properties.getRpcUrls().isEmpty()) {
            throw new IllegalStateException("tidemall.chain.rpc-urls must not be empty when the chain indexer is enabled");
        }
        this.web3j = Web3j.build(new HttpService(properties.getRpcUrls().getFirst()));
    }

    @Override
    public long latestBlockNumber() {
        try {
            return web3j.ethBlockNumber().send().getBlockNumber().longValueExact();
        } catch (Exception ex) {
            throw new IllegalStateException("failed to read latest block", ex);
        }
    }

    @Override
    public Optional<BlockRef> blockByNumber(long number) {
        try {
            EthBlock response = web3j.ethGetBlockByNumber(
                    DefaultBlockParameter.valueOf(BigInteger.valueOf(number)), false).send();
            EthBlock.Block block = response.getBlock();
            if (block == null) {
                return Optional.empty();
            }
            return Optional.of(new BlockRef(block.getNumber().longValueExact(), block.getHash(),
                    block.getTimestamp().longValueExact()));
        } catch (Exception ex) {
            throw new IllegalStateException("failed to read block " + number, ex);
        }
    }

    @Override
    public List<ChainLog> getLogs(long fromBlock, long toBlock, String address) {
        try {
            org.web3j.protocol.core.methods.request.EthFilter filter =
                    new org.web3j.protocol.core.methods.request.EthFilter(
                            DefaultBlockParameter.valueOf(BigInteger.valueOf(fromBlock)),
                            DefaultBlockParameter.valueOf(BigInteger.valueOf(toBlock)),
                            address);
            EthLog response = web3j.ethGetLogs(filter).send();
            if (response.hasError()) {
                throw new IllegalStateException("eth_getLogs failed: " + response.getError().getMessage());
            }
            return response.getLogs().stream()
                    .filter(item -> item instanceof EthLog.LogResult)
                    .map(item -> (org.web3j.protocol.core.methods.response.Log) item.get())
                    .map(log -> new ChainLog(
                            log.getBlockNumber().longValueExact(),
                            log.getBlockHash(),
                            log.getTransactionHash(),
                            log.getLogIndex().intValueExact(),
                            log.getAddress(),
                            List.copyOf(log.getTopics()),
                            log.getData()))
                    .toList();
        } catch (Exception ex) {
            throw new IllegalStateException("failed to read logs", ex);
        }
    }

    @PreDestroy
    void close() {
        web3j.shutdown();
    }
}
