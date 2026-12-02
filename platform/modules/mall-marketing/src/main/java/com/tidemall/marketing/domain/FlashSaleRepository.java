package com.tidemall.marketing.domain;

import java.util.List;
import java.util.UUID;

public interface FlashSaleRepository {
    FlashSale save(FlashSale sale);
    List<FlashSale> findByStatusOrderByStartsAtDesc(MarketingStatus status);
    List<FlashSale> findAllByOrderByStartsAtDesc();
}
