package com.tidemall.marketing.infra;

import com.tidemall.marketing.domain.FlashSale;
import com.tidemall.marketing.domain.FlashSaleRepository;
import com.tidemall.marketing.domain.MarketingStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.UUID;

@Repository
public interface JpaFlashSaleRepository extends JpaRepository<FlashSale, UUID>, FlashSaleRepository {
    @Override
    List<FlashSale> findByStatusOrderByStartsAtDesc(MarketingStatus status);

    @Override
    List<FlashSale> findAllByOrderByStartsAtDesc();
}
