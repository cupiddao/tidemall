package com.tidemall.app.mobile.web;

import com.tidemall.common.security.CurrentUser;
import com.tidemall.common.web.ApiResponse;
import com.tidemall.marketing.api.MarketingApi;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/app/v1/coupons")
public class CouponController {

    private final MarketingApi marketingApi;

    public CouponController(MarketingApi marketingApi) {
        this.marketingApi = marketingApi;
    }

    @GetMapping
    public ApiResponse<List<MarketingApi.CouponView>> list() {
        return ApiResponse.ok(marketingApi.activeCoupons(CurrentUser.idOrNull()));
    }

    @GetMapping("/mine")
    public ApiResponse<List<MarketingApi.CouponClaimView>> mine(
            @RequestParam(required = false) String status) {
        return ApiResponse.ok(marketingApi.myCoupons(CurrentUser.requireId(), status));
    }

    @PostMapping("/{couponId}:claim")
    public ApiResponse<MarketingApi.CouponView> claim(@PathVariable UUID couponId) {
        return ApiResponse.ok(marketingApi.claim(CurrentUser.requireId(), couponId));
    }

    @PostMapping("/apply")
    public ApiResponse<MarketingApi.CouponApplication> apply(@Valid @RequestBody ApplyRequest request) {
        return ApiResponse.ok(marketingApi.applyCoupon(CurrentUser.requireId(), request.code(),
                request.subtotalMinor(), request.merchantId(), List.of()));
    }

    public record ApplyRequest(@NotBlank @Size(max = 32) String code,
                               @Min(0) long subtotalMinor,
                               UUID merchantId) {
    }
}
