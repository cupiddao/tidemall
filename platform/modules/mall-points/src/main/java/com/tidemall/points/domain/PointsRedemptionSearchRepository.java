package com.tidemall.points.domain;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

/**
 * 兑换记录筛选查询。由 infra 用 EntityManager 动态拼 JPQL 实现，
 * 避免 `:param is null` 在 PostgreSQL 上出现参数类型无法推断的问题。
 */
public interface PointsRedemptionSearchRepository {

    Page<PointsRedemption> search(RedemptionQuery query, Pageable pageable);
}
