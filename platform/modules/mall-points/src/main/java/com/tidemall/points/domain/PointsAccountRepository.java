package com.tidemall.points.domain;

import java.util.Optional;
import java.util.UUID;

public interface PointsAccountRepository {

    Optional<PointsAccount> findById(UUID userId);

    Optional<PointsAccount> findByIdForUpdate(UUID userId);

    /** 幂等占位：账户行不存在时插入，存在时无操作。 */
    void ensureExists(UUID userId);

    PointsAccount save(PointsAccount account);
}
