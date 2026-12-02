package com.tidemall.app.worker;

import com.tidemall.fulfillment.api.FulfillmentApi;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.time.Instant;

@Component
public class AutoCompleteJob {

    private static final Logger log = LoggerFactory.getLogger(AutoCompleteJob.class);

    private final FulfillmentApi fulfillmentApi;
    private final Duration autoCompleteAfter;

    public AutoCompleteJob(FulfillmentApi fulfillmentApi,
                           @Value("${tidemall.worker.auto-complete-after:P7D}") Duration autoCompleteAfter) {
        this.fulfillmentApi = fulfillmentApi;
        this.autoCompleteAfter = autoCompleteAfter;
    }

    @Scheduled(fixedDelayString = "${tidemall.worker.auto-complete-scan-ms:60000}",
            initialDelayString = "${tidemall.worker.auto-complete-initial-delay-ms:30000}")
    public void run() {
        try {
            int completed = fulfillmentApi.autoComplete(Instant.now().minus(autoCompleteAfter), 200);
            if (completed > 0) {
                log.info("auto completed {} shipped orders", completed);
            }
        } catch (RuntimeException ex) {
            log.error("failed to auto complete shipped orders", ex);
        }
    }
}
