package com.tidemall.app.admin.web;

import com.tidemall.common.core.BizException;
import com.tidemall.common.core.CommonErrorCode;
import com.tidemall.common.security.RequireRole;
import com.tidemall.common.web.ApiResponse;
import com.tidemall.points.api.PointsAdminApi;
import com.tidemall.points.api.PointsApi;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/admin/v1/points")
@RequireRole("PLATFORM_ADMIN")
public class PointsController {

    private final PointsAdminApi pointsAdminApi;

    public PointsController(PointsAdminApi pointsAdminApi) {
        this.pointsAdminApi = pointsAdminApi;
    }

    @GetMapping("/products")
    public ApiResponse<List<PointsApi.ProductView>> products() {
        return ApiResponse.ok(pointsAdminApi.listProducts());
    }

    @PostMapping("/products")
    public ApiResponse<PointsApi.ProductView> createProduct(
            @Valid @RequestBody PointsAdminApi.CreateProductCommand command) {
        return ApiResponse.ok(pointsAdminApi.createProduct(command));
    }

    @PostMapping("/products/{productId}:status")
    public ApiResponse<PointsApi.ProductView> changeStatus(
            @PathVariable UUID productId,
            @Valid @RequestBody PointsAdminApi.ChangeStatusCommand command) {
        return ApiResponse.ok(pointsAdminApi.changeProductStatus(productId, command));
    }

    @PutMapping("/products/{productId}")
    public ApiResponse<PointsApi.ProductView> updateProduct(
            @PathVariable UUID productId,
            @Valid @RequestBody PointsAdminApi.UpdateProductCommand command) {
        return ApiResponse.ok(pointsAdminApi.updateProduct(productId, command));
    }

    @DeleteMapping("/products/{productId}")
    public ApiResponse<Void> deleteProduct(@PathVariable UUID productId) {
        pointsAdminApi.deleteProduct(productId);
        return ApiResponse.ok(null);
    }

    @GetMapping("/users/{wallet}")
    public ApiResponse<PointsAdminApi.PointsAdminView> account(@PathVariable String wallet) {
        return ApiResponse.ok(pointsAdminApi.account(wallet));
    }

    @PostMapping("/grants")
    public ApiResponse<PointsAdminApi.PointsAdminView> grant(
            @Valid @RequestBody PointsAdminApi.GrantCommand command) {
        return ApiResponse.ok(pointsAdminApi.grant(command));
    }

    @GetMapping("/ledger")
    public ApiResponse<List<PointsAdminApi.LedgerView>> ledger(
            @RequestParam(required = false) UUID userId) {
        if (userId == null) {
            throw new BizException(CommonErrorCode.VALIDATION_FAILED, "userId is required");
        }
        return ApiResponse.ok(pointsAdminApi.ledger(userId));
    }

    @GetMapping("/redemptions")
    public ApiResponse<List<PointsApi.RedemptionView>> redemptions(
            @RequestParam(required = false) UUID userId) {
        return ApiResponse.ok(pointsAdminApi.redemptions(userId));
    }
}
