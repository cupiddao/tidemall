package com.tidemall.points.domain;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface PointsProductRepository {

    PointsProduct save(PointsProduct product);

    Optional<PointsProduct> findById(UUID id);

    Optional<PointsProduct> findByIdForUpdate(UUID id);

    List<PointsProduct> findByStatusAndDeletedAtIsNullOrderBySortAsc(PointsProductStatus status);

    List<PointsProduct> findAllByDeletedAtIsNullOrderByCreatedAtDesc();
}
