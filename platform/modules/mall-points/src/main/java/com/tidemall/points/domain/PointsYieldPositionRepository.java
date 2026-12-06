package com.tidemall.points.domain;

import org.springframework.data.domain.Pageable;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface PointsYieldPositionRepository {

    PointsYieldPosition save(PointsYieldPosition position);

    Optional<PointsYieldPosition> findByIdForUpdate(UUID id);

    List<PointsYieldPosition> findDue(PointsYieldStatus status, Instant now, Pageable pageable);

    List<PointsYieldPosition> findByUserIdOrderByCreatedAtDesc(UUID userId);
}
