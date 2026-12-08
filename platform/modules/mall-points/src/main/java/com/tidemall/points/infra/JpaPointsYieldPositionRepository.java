package com.tidemall.points.infra;

import com.tidemall.points.domain.PointsYieldPosition;
import com.tidemall.points.domain.PointsYieldPositionRepository;
import com.tidemall.points.domain.PointsYieldStatus;
import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public interface JpaPointsYieldPositionRepository extends JpaRepository<PointsYieldPosition, UUID>,
        PointsYieldPositionRepository {

    @Override
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select p from PointsYieldPosition p where p.id = :id")
    Optional<PointsYieldPosition> findByIdForUpdate(@Param("id") UUID id);

    @Override
    @Query("select p from PointsYieldPosition p "
            + "where p.status = :status and p.nextPayoutAt <= :now "
            + "order by p.nextPayoutAt asc")
    List<PointsYieldPosition> findDue(@Param("status") PointsYieldStatus status,
                                      @Param("now") Instant now, Pageable pageable);

    @Override
    List<PointsYieldPosition> findByUserIdOrderByCreatedAtDesc(UUID userId);
}
