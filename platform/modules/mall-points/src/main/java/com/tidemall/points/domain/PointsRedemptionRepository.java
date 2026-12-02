package com.tidemall.points.domain;

import java.util.List;
import java.util.UUID;

public interface PointsRedemptionRepository {

    PointsRedemption save(PointsRedemption redemption);

    long countByUserIdAndProductId(UUID userId, UUID productId);

    List<PointsRedemption> findByUserIdOrderByCreatedAtDesc(UUID userId);

    List<PointsRedemption> findTop200ByOrderByCreatedAtDesc();
}
