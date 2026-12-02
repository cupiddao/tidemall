package com.tidemall.app.mobile.web;

import com.tidemall.catalog.api.CatalogApi;
import com.tidemall.common.security.CurrentUser;
import com.tidemall.common.web.ApiResponse;
import com.tidemall.marketing.api.MarketingApi;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@RestController
@RequestMapping("/api/app/v1")
public class HomeController {

    private final MarketingApi marketingApi;
    private final CatalogApi catalogApi;

    public HomeController(MarketingApi marketingApi, CatalogApi catalogApi) {
        this.marketingApi = marketingApi;
        this.catalogApi = catalogApi;
    }

    @GetMapping("/home")
    public ApiResponse<HomeResponse> home() {
        UUID userId = CurrentUser.idOrNull();
        MarketingApi.HomeView marketing = marketingApi.home(userId);
        List<FloorResponse> floors = marketing.floors().stream()
                .map(floor -> new FloorResponse(floor.id(), floor.code(), floor.title(), floor.subtitle(),
                        floor.floorType(), floor.config(), floor.sort(), products(floor.config())))
                .toList();
        return ApiResponse.ok(new HomeResponse(marketing.banners(), floors, marketing.flashSales(),
                marketing.coupons(), catalogApi.searchPublic(null, null, 1, 10).items()));
    }

    private List<CatalogApi.ProductSummary> products(Map<String, Object> config) {
        Object raw = config == null ? null : config.get("spuIds");
        if (!(raw instanceof List<?> values)) {
            return List.of();
        }
        List<UUID> ids = new ArrayList<>();
        for (Object value : values) {
            try {
                ids.add(UUID.fromString(String.valueOf(value)));
            } catch (IllegalArgumentException ignored) {
                // ignore malformed CMS entries
            }
        }
        return catalogApi.getPublicProducts(ids);
    }

    public record HomeResponse(List<MarketingApi.BannerView> banners,
                               List<FloorResponse> floors,
                               List<MarketingApi.FlashSaleView> flashSales,
                               List<MarketingApi.CouponView> coupons,
                               List<CatalogApi.ProductSummary> recommended) {
    }

    public record FloorResponse(UUID id,
                                String code,
                                String title,
                                String subtitle,
                                String floorType,
                                Map<String, Object> config,
                                int sort,
                                List<CatalogApi.ProductSummary> products) {
    }
}
