package com.tidemall.app.admin.web;

import com.tidemall.common.security.RequireRole;
import com.tidemall.common.web.ApiResponse;
import com.tidemall.marketing.api.MarketingAdminApi;
import com.tidemall.marketing.api.MarketingApi;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/admin/v1/marketing")
@RequireRole("PLATFORM_ADMIN")
public class MarketingController {

    private final MarketingAdminApi marketingAdminApi;

    public MarketingController(MarketingAdminApi marketingAdminApi) {
        this.marketingAdminApi = marketingAdminApi;
    }

    @GetMapping("/banners")
    public ApiResponse<List<MarketingApi.BannerView>> banners() {
        return ApiResponse.ok(marketingAdminApi.listBanners());
    }

    @PostMapping("/banners")
    public ApiResponse<MarketingApi.BannerView> createBanner(
            @Valid @RequestBody MarketingAdminApi.CreateBannerCommand command) {
        return ApiResponse.ok(marketingAdminApi.createBanner(command));
    }

    @GetMapping("/floors")
    public ApiResponse<List<MarketingApi.FloorView>> floors() {
        return ApiResponse.ok(marketingAdminApi.listFloors());
    }

    @PostMapping("/floors")
    public ApiResponse<MarketingApi.FloorView> createFloor(
            @Valid @RequestBody MarketingAdminApi.CreateFloorCommand command) {
        return ApiResponse.ok(marketingAdminApi.createFloor(command));
    }

    @GetMapping("/flash-sales")
    public ApiResponse<List<MarketingApi.FlashSaleView>> flashSales() {
        return ApiResponse.ok(marketingAdminApi.listFlashSales());
    }

    @PostMapping("/flash-sales")
    public ApiResponse<MarketingApi.FlashSaleView> createFlashSale(
            @Valid @RequestBody MarketingAdminApi.CreateFlashSaleCommand command) {
        return ApiResponse.ok(marketingAdminApi.createFlashSale(command));
    }

    @GetMapping("/coupons")
    public ApiResponse<List<MarketingAdminApi.MarketingAdminView>> coupons() {
        return ApiResponse.ok(marketingAdminApi.listCoupons());
    }

    @PostMapping("/coupons")
    public ApiResponse<MarketingAdminApi.MarketingAdminView> createCoupon(
            @Valid @RequestBody MarketingAdminApi.CreateCouponCommand command) {
        return ApiResponse.ok(marketingAdminApi.createCoupon(command));
    }
}
