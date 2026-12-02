package com.tidemall.points.infra;

import com.tidemall.points.domain.PointsProduct;
import com.tidemall.points.domain.PointsProductRepository;
import com.tidemall.points.domain.PointsProductStatus;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public interface JpaPointsProductRepository extends JpaRepository<PointsProduct, UUID>, PointsProductRepository {

    @Override
    Optional<PointsProduct> findById(UUID id);

    @Override
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select p from PointsProduct p where p.id = :id")
    Optional<PointsProduct> findByIdForUpdate(@Param("id") UUID id);

    @Override
    List<PointsProduct> findByStatusAndDeletedAtIsNullOrderBySortAsc(PointsProductStatus status);

    @Override
    List<PointsProduct> findAllByDeletedAtIsNullOrderByCreatedAtDesc();
}
