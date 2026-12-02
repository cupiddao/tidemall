package com.tidemall.marketing.infra;

import com.tidemall.marketing.domain.HomeFloor;
import com.tidemall.marketing.domain.HomeFloorRepository;
import com.tidemall.marketing.domain.MarketingStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public interface JpaHomeFloorRepository extends JpaRepository<HomeFloor, UUID>, HomeFloorRepository {
    @Override
    List<HomeFloor> findByStatusOrderBySortAsc(MarketingStatus status);

    @Override
    Optional<HomeFloor> findByCode(String code);
}
