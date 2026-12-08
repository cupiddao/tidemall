package com.tidemall.points.domain;

import java.util.Collection;
import java.util.List;
import java.util.UUID;

public interface PointsCatalogRedemptionRepository {

    PointsCatalogRedemption save(PointsCatalogRedemption redemption);

    List<PointsCatalogRedemption> findByUserIdOrderByCreatedAtDesc(UUID userId);

    List<PointsCatalogRedemption> findTop50ByUserIdInOrderByCreatedAtDesc(Collection<UUID> userIds);
}
