package com.tidemall.app.worker;

import com.tidemall.settlement.api.SettlementApi;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
public class SettlementSyncJob {

    private static final Logger log = LoggerFactory.getLogger(SettlementSyncJob.class);

    private final SettlementApi settlementApi;

    public SettlementSyncJob(SettlementApi settlementApi) {
        this.settlementApi = settlementApi;
    }

    @Scheduled(fixedDelayString = "${tidemall.worker.settlement-sync-ms:30000}",
            initialDelayString = "${tidemall.worker.settlement-sync-initial-delay-ms:15000}")
    public void run() {
        try {
            int synced = settlementApi.syncAll(200);
            if (synced > 0) {
                log.debug("settlement synced {} orders", synced);
            }
        } catch (RuntimeException ex) {
            log.error("failed to sync settlement ledger", ex);
        }
    }
}
