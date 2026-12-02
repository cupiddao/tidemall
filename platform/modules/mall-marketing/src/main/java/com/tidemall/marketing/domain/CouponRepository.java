package com.tidemall.marketing.domain;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface CouponRepository {
    Coupon save(Coupon coupon);
    Optional<Coupon> findByCode(String code);
    Optional<Coupon> findById(UUID id);
    List<Coupon> findByStatusOrderByCreatedAtDesc(MarketingStatus status);
    List<Coupon> findAllByOrderByCreatedAtDesc();
}
