package com.tidemall.points.domain;

import java.util.List;
import java.util.UUID;

public interface PointsRedemptionRepository {

    PointsRedemption save(PointsRedemption redemption);

    /** 该用户在该商品上已兑换的总份数（用于每人限兑）。 */
    long sumQuantityByUserIdAndProductId(UUID userId, UUID productId);

    List<PointsRedemption> findByUserIdOrderByCreatedAtDesc(UUID userId);

    List<PointsRedemption> findTop200ByOrderByCreatedAtDesc();

}
