package com.tidemall.marketing.infra;

import com.tidemall.marketing.domain.Banner;
import com.tidemall.marketing.domain.BannerRepository;
import com.tidemall.marketing.domain.MarketingStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public interface JpaBannerRepository extends JpaRepository<Banner, UUID>, BannerRepository {
    @Override
    List<Banner> findByStatusOrderBySortAsc(MarketingStatus status);

    @Override
    Optional<Banner> findById(UUID id);
}
