package com.tidemall.points.domain;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/** 后台产出记录（YIELD 流水）查询。 */
public interface YieldSearchRepository {

    Page<PointsLedger> search(List<UUID> userIds, Instant createdFrom, Instant createdTo,
                              Pageable pageable);
}
