package com.tidemall.points.app;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.time.Duration;

/** 积分产出周期配置；生产默认 10 天，测试环境可设为 PT10M。 */
@ConfigurationProperties(prefix = "tidemall.points.yield")
public class PointsYieldProperties {

    private Duration period = Duration.ofDays(10);
    private int totalPeriods = 18;

    public Duration getPeriod() {
        return period;
    }

    public void setPeriod(Duration period) {
        if (period == null || period.isNegative() || period.isZero()) {
            throw new IllegalArgumentException("yield period must be positive");
        }
        this.period = period;
    }

    public int getTotalPeriods() {
        return totalPeriods;
    }

    public void setTotalPeriods(int totalPeriods) {
        if (totalPeriods < 1) {
            throw new IllegalArgumentException("totalPeriods must be positive");
        }
        this.totalPeriods = totalPeriods;
    }
}
