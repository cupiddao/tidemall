package com.tidemall.app.worker;

import com.tidemall.order.api.OrderApi;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
public class OrderTimeoutJob {

    private static final Logger log = LoggerFactory.getLogger(OrderTimeoutJob.class);

    private final OrderApi orderApi;

    public OrderTimeoutJob(OrderApi orderApi) {
        this.orderApi = orderApi;
    }

    @Scheduled(fixedDelayString = "${tidemall.worker.order-timeout-scan-ms:30000}",
            initialDelayString = "${tidemall.worker.order-timeout-initial-delay-ms:10000}")
    public void closeExpiredOrders() {
        try {
            int closed = orderApi.closeExpired(100);
            if (closed > 0) {
                log.info("closed {} expired orders", closed);
            }
        } catch (RuntimeException ex) {
            log.error("failed to close expired orders", ex);
        }
    }
}
