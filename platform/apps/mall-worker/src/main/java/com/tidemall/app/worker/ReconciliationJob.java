package com.tidemall.app.worker;

import com.tidemall.payment.api.PaymentApi;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.LocalDate;

@Component
public class ReconciliationJob {

    private static final Logger log = LoggerFactory.getLogger(ReconciliationJob.class);

    private final PaymentApi paymentApi;

    public ReconciliationJob(PaymentApi paymentApi) {
        this.paymentApi = paymentApi;
    }

    @Scheduled(cron = "${tidemall.worker.recon-cron:0 0 2 * * *}")
    public void runDaily() {
        runFor(LocalDate.now().minusDays(1));
    }

    /**
     * Reconciles one UTC day. Safe to re-run: the report is upserted on
     * {@code (reportDate, chainId)}, so a scheduled retry or a manual trigger for a
     * date that already has a report refreshes it instead of failing on the unique key.
     */
    public void runFor(LocalDate date) {
        try {
            PaymentApi.ReconReportView report = paymentApi.reconcile(date);
            log.info("reconciliation {} chain={}: total={} confirmed={} mismatches={}",
                    report.reportDate(), report.chainId(), report.totalIntents(),
                    report.confirmedIntents(), report.mismatches());
        } catch (RuntimeException ex) {
            log.error("daily reconciliation failed for {}", date, ex);
        }
    }
}
