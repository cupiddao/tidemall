package com.tidemall.points.domain;

import java.util.List;
import java.util.UUID;

public interface PointsLedgerRepository {

    PointsLedger save(PointsLedger ledger);

    List<PointsLedger> findTop50ByUserIdOrderByCreatedAtDesc(UUID userId);

    List<PointsLedger> findTop50ByUserIdAndTypeOrderByCreatedAtDesc(UUID userId, PointsLedgerType type);
}
