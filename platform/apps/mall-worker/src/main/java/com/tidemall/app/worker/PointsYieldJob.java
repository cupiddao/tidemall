package com.tidemall.app.worker;

import com.tidemall.points.api.PointsYieldApi;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
public class PointsYieldJob {

    private static final Logger log = LoggerFactory.getLogger(PointsYieldJob.class);

    private final PointsYieldApi pointsYieldApi;

    public PointsYieldJob(PointsYieldApi pointsYieldApi) {
        this.pointsYieldApi = pointsYieldApi;
    }

    @Scheduled(fixedDelayString = "${tidemall.worker.points-yield-scan-ms:60000}",
            initialDelayString = "${tidemall.worker.points-yield-initial-delay-ms:15000}")
    public void accruePointsYield() {
        try {
            int paid = pointsYieldApi.accrueDue(200);
            if (paid > 0) {
                log.info("accrued points yield for {} positions", paid);
            }
        } catch (RuntimeException ex) {
            log.error("failed to accrue points yield", ex);
        }
    }
}
