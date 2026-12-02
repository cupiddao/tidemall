package com.tidemall.points.domain;

import java.time.Instant;
import java.util.Collection;
import java.util.UUID;

/**
 * 后台兑换记录筛选条件；字段为 null 表示该维度不过滤。
 */
public record RedemptionQuery(UUID productId,
                              PointsRedemptionStatus status,
                              Instant createdFrom,
                              Instant createdTo,
                              Collection<UUID> userIds) {

    public static RedemptionQuery of(UUID productId, PointsRedemptionStatus status,
                                     Instant createdFrom, Instant createdTo, Collection<UUID> userIds) {
        return new RedemptionQuery(productId, status, createdFrom, createdTo, userIds);
    }
}
