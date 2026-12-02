package com.tidemall.marketing.domain;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface BannerRepository {
    Banner save(Banner banner);
    List<Banner> findByStatusOrderBySortAsc(MarketingStatus status);
    Optional<Banner> findById(UUID id);
}
