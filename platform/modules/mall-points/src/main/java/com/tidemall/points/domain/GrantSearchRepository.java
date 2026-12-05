package com.tidemall.points.domain;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/** 积分发放记录检索（ledger 中 type=GRANT 的流水）。 */
public interface GrantSearchRepository {

    Page<PointsLedger> search(List<UUID> userIds, Instant createdFrom, Instant createdTo, Pageable pageable);
}
