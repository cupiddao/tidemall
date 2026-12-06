package com.tidemall.points.api;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * 积分产出：兑换积分商品后按本金每 10 天产出一次积分，共 18 期（180 天）。
 * 月化率可在后台设置，调整后从下一期开始按新月化计算。
 */
public interface PointsYieldApi {

    int PERIOD_DAYS = 10;
    int TOTAL_PERIODS = 18;
    int TOTAL_DAYS = PERIOD_DAYS * TOTAL_PERIODS;

    YieldSettingsView settings();

    YieldSettingsView updateSettings(UpdateYieldSettingsCommand command);

    YieldOverviewView overview(UUID userId);

    /** 结算所有到期仓位，返回实际产生产出的仓位数（供 worker 定时调用）。 */
    int accrueDue(int limit);

    record YieldSettingsView(int monthlyRateBps, int pointsPerUsdt, Instant updatedAt) {
    }

    record UpdateYieldSettingsCommand(@Min(0) @Max(10000) int monthlyRateBps,
                                     @Min(1) @Max(1000000) int pointsPerUsdt) {
    }

    record YieldPositionView(UUID id,
                             UUID redemptionId,
                             String productTitle,
                             long principal,
                             long totalYield,
                             long estimatedPeriodYield,
                             int periodsPaid,
                             int totalPeriods,
                             String status,
                             Instant startsAt,
                             Instant nextPayoutAt,
                             Instant endsAt) {
    }

    record YieldRecordView(UUID id, long points, String remark, Instant createdAt) {
    }

    record YieldOverviewView(int monthlyRateBps,
                             int totalPeriods,
                             long totalPrincipal,
                             long totalYield,
                             int activeCount,
                             List<YieldPositionView> positions,
                             List<YieldRecordView> records) {
    }
}
