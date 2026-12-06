package com.tidemall.points.infra;

import com.tidemall.points.domain.PointsLedger;
import com.tidemall.points.domain.PointsLedgerRepository;
import com.tidemall.points.domain.PointsLedgerType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.UUID;

@Repository
public interface JpaPointsLedgerRepository extends JpaRepository<PointsLedger, UUID>, PointsLedgerRepository {

    @Override
    List<PointsLedger> findTop50ByUserIdOrderByCreatedAtDesc(UUID userId);

    @Override
    List<PointsLedger> findTop50ByUserIdAndTypeOrderByCreatedAtDesc(UUID userId, PointsLedgerType type);
}
