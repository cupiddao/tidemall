package com.tidemall.points.domain;

import java.util.List;
import java.util.UUID;

public interface PointsCatalogRedemptionRepository {

    PointsCatalogRedemption save(PointsCatalogRedemption redemption);

    List<PointsCatalogRedemption> findByUserIdOrderByCreatedAtDesc(UUID userId);
}
