package com.tidemall.points.infra;

import com.tidemall.points.domain.PointsRedemption;
import com.tidemall.points.domain.PointsRedemptionRepository;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.UUID;

@Repository
public interface JpaPointsRedemptionRepository extends JpaRepository<PointsRedemption, UUID>,
        PointsRedemptionRepository {

    @Override
    @Query("select coalesce(sum(r.quantity), 0L) from PointsRedemption r "
            + "where r.userId = :userId and r.productId = :productId")
    long sumQuantityByUserIdAndProductId(@Param("userId") UUID userId, @Param("productId") UUID productId);

    @Override
    List<PointsRedemption> findByUserIdOrderByCreatedAtDesc(UUID userId);

    @Override
    List<PointsRedemption> findTop200ByOrderByCreatedAtDesc();
}
