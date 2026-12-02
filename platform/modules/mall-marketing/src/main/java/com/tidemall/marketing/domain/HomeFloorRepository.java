package com.tidemall.marketing.domain;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface HomeFloorRepository {
    HomeFloor save(HomeFloor floor);
    List<HomeFloor> findByStatusOrderBySortAsc(MarketingStatus status);
    Optional<HomeFloor> findByCode(String code);
}
