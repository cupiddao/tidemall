package com.tidemall.order.app;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

import java.time.Duration;

@Component
@ConfigurationProperties(prefix = "tidemall.order")
public class OrderProperties {

    private boolean enabled = true;
    private Duration paymentTtl = Duration.ofMinutes(15);

    public boolean isEnabled() {
        return enabled;
    }

    public void setEnabled(boolean enabled) {
        this.enabled = enabled;
    }

    public Duration getPaymentTtl() {
        return paymentTtl;
    }

    public void setPaymentTtl(Duration paymentTtl) {
        this.paymentTtl = paymentTtl;
    }
}
