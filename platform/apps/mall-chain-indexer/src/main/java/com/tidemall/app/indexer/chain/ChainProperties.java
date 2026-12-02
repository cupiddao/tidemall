package com.tidemall.app.indexer.chain;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;

@Component
@ConfigurationProperties(prefix = "tidemall.chain")
public class ChainProperties {

    private boolean enabled;
    private long chainId = 97;
    private List<String> rpcUrls = new ArrayList<>();
    private String routerAddress = "0x0000000000000000000000000000000000000000";
    private String usdtAddress = "0x0000000000000000000000000000000000000000";
    private int confirmations = 3;
    private long pollIntervalMs = 3000;
    private Long startBlock;
    private int reorgWindow = 64;

    public boolean isEnabled() {
        return enabled;
    }

    public void setEnabled(boolean enabled) {
        this.enabled = enabled;
    }

    public long getChainId() {
        return chainId;
    }

    public void setChainId(long chainId) {
        this.chainId = chainId;
    }

    public List<String> getRpcUrls() {
        return rpcUrls;
    }

    public void setRpcUrls(List<String> rpcUrls) {
        this.rpcUrls = rpcUrls == null ? new ArrayList<>() : rpcUrls;
    }

    public String getRouterAddress() {
        return routerAddress;
    }

    public void setRouterAddress(String routerAddress) {
        this.routerAddress = routerAddress;
    }

    public String getUsdtAddress() {
        return usdtAddress;
    }

    public void setUsdtAddress(String usdtAddress) {
        this.usdtAddress = usdtAddress;
    }

    public int getConfirmations() {
        return confirmations;
    }

    public void setConfirmations(int confirmations) {
        this.confirmations = confirmations;
    }

    public long getPollIntervalMs() {
        return pollIntervalMs;
    }

    public void setPollIntervalMs(long pollIntervalMs) {
        this.pollIntervalMs = pollIntervalMs;
    }

    public Long getStartBlock() {
        return startBlock;
    }

    public void setStartBlock(Long startBlock) {
        this.startBlock = startBlock;
    }

    public int getReorgWindow() {
        return reorgWindow;
    }

    public void setReorgWindow(int reorgWindow) {
        this.reorgWindow = reorgWindow;
    }
}
