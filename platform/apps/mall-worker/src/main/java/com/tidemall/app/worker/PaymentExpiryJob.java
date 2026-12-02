package com.tidemall.app.worker;

import com.tidemall.payment.api.PaymentApi;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
public class PaymentExpiryJob {

    private static final Logger log = LoggerFactory.getLogger(PaymentExpiryJob.class);

    private final PaymentApi paymentApi;

    public PaymentExpiryJob(PaymentApi paymentApi) {
        this.paymentApi = paymentApi;
    }

    @Scheduled(fixedDelayString = "${tidemall.worker.payment-expiry-scan-ms:60000}",
            initialDelayString = "${tidemall.worker.payment-expiry-initial-delay-ms:20000}")
    public void expireIntents() {
        try {
            int expired = paymentApi.expireIntents(200);
            if (expired > 0) {
                log.info("expired {} payment intents", expired);
            }
        } catch (RuntimeException ex) {
            log.error("failed to expire payment intents", ex);
        }
    }
}
