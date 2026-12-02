package com.tidemall.points.infra;

import com.tidemall.points.domain.PointsRedemption;
import com.tidemall.points.domain.PointsRedemptionRepository;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.UUID;

@Repository
public interface JpaPointsRedemptionRepository extends JpaRepository<PointsRedemption, UUID>,
        PointsRedemptionRepository {

    @Override
    long countByUserIdAndProductId(UUID userId, UUID productId);

    @Override
    List<PointsRedemption> findByUserIdOrderByCreatedAtDesc(UUID userId);

    @Override
    List<PointsRedemption> findTop200ByOrderByCreatedAtDesc();
}
