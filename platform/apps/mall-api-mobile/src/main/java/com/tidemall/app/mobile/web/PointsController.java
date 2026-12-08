package com.tidemall.app.mobile.web;

import com.tidemall.common.security.CurrentUser;
import com.tidemall.common.web.ApiResponse;
import com.tidemall.points.api.PointsApi;
import com.tidemall.points.api.PointsCatalogApi;
import com.tidemall.points.api.PointsYieldApi;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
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
@RequestMapping("/api/app/v1/points")
public class PointsController {

    private final PointsApi pointsApi;
    private final PointsYieldApi pointsYieldApi;
    private final PointsCatalogApi pointsCatalogApi;

    public PointsController(PointsApi pointsApi, PointsYieldApi pointsYieldApi,
                            PointsCatalogApi pointsCatalogApi) {
        this.pointsApi = pointsApi;
        this.pointsYieldApi = pointsYieldApi;
        this.pointsCatalogApi = pointsCatalogApi;
    }

    @GetMapping("/rate")
    public ApiResponse<RateView> rate() {
        return ApiResponse.ok(new RateView(pointsCatalogApi.pointsPerUsdt()));
    }

    public record RateView(int pointsPerUsdt) {
    }

    @PostMapping("/catalog:redeem")
    public ApiResponse<PointsCatalogApi.CatalogRedemptionView> redeemCatalog(
            @Valid @RequestBody PointsCatalogApi.CatalogRedeemCommand command) {
        return ApiResponse.ok(pointsCatalogApi.redeem(CurrentUser.requireId(), command));
    }

    @GetMapping("/catalog-redemptions")
    public ApiResponse<List<PointsCatalogApi.CatalogRedemptionView>> catalogRedemptions() {
        return ApiResponse.ok(pointsCatalogApi.myRedemptions(CurrentUser.requireId()));
    }

    @GetMapping("/yields")
    public ApiResponse<PointsYieldApi.YieldOverviewView> yields() {
        return ApiResponse.ok(pointsYieldApi.overview(CurrentUser.requireId()));
    }

    @GetMapping("/account")
    public ApiResponse<PointsApi.AccountView> account() {
        return ApiResponse.ok(pointsApi.account(CurrentUser.requireId()));
    }

    @GetMapping("/products")
    public ApiResponse<List<PointsApi.ProductView>> products() {
        return ApiResponse.ok(pointsApi.products(CurrentUser.idOrNull()));
    }

    @PostMapping("/products/{productId}:redeem")
    public ApiResponse<PointsApi.RedemptionView> redeem(
            @PathVariable UUID productId,
            @Valid @RequestBody RedeemRequest request) {
        int quantity = request.quantity() == null ? 1 : request.quantity();
        return ApiResponse.ok(pointsApi.redeem(CurrentUser.requireId(), productId, quantity,
                request.paymentPassword()));
    }

    public record RedeemRequest(@Min(1) Integer quantity, @NotBlank String paymentPassword) {
    }

    @GetMapping("/team/catalog-redemptions")
    public ApiResponse<PointsApi.TeamCatalogRedemptionsView> teamCatalogRedemptions() {
        return ApiResponse.ok(pointsApi.teamCatalogRedemptions(CurrentUser.requireId()));
    }

    @GetMapping("/team/redemptions")
    public ApiResponse<PointsApi.TeamRedemptionsView> teamRedemptions(
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "10") int size) {
        return ApiResponse.ok(pointsApi.teamRedemptions(CurrentUser.requireId(), page, size));
    }

    @GetMapping("/redemptions")
    public ApiResponse<List<PointsApi.RedemptionView>> redemptions() {
        return ApiResponse.ok(pointsApi.myRedemptions(CurrentUser.requireId()));
    }
}
