package com.tidemall.points.infra;

import com.tidemall.points.domain.PointsCatalogRedemption;
import com.tidemall.points.domain.PointsCatalogRedemptionRepository;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.Collection;
import java.util.List;
import java.util.UUID;

@Repository
public interface JpaPointsCatalogRedemptionRepository
        extends JpaRepository<PointsCatalogRedemption, UUID>, PointsCatalogRedemptionRepository {

    @Override
    List<PointsCatalogRedemption> findByUserIdOrderByCreatedAtDesc(UUID userId);

    @Override
    List<PointsCatalogRedemption> findTop50ByUserIdInOrderByCreatedAtDesc(Collection<UUID> userIds);
}
