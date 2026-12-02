package com.tidemall.marketing.infra;

import com.tidemall.marketing.domain.Coupon;
import com.tidemall.marketing.domain.CouponClaim;
import com.tidemall.marketing.domain.CouponClaimStatus;
import com.tidemall.marketing.domain.CouponRepository;
import com.tidemall.marketing.domain.MarketingStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public interface JpaCouponRepository extends JpaRepository<Coupon, UUID>, CouponRepository {
    @Override
    Optional<Coupon> findByCode(String code);

    @Override
    Optional<Coupon> findById(UUID id);

    @Override
    List<Coupon> findByStatusOrderByCreatedAtDesc(MarketingStatus status);

    @Override
    List<Coupon> findAllByOrderByCreatedAtDesc();
}
