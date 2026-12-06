package com.tidemall.app.admin.web;

import com.tidemall.catalog.api.CatalogApi;
import com.tidemall.common.core.PageResult;
import com.tidemall.common.security.CurrentUser;
import com.tidemall.common.security.RequireRole;
import com.tidemall.common.web.ApiResponse;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

@RestController
@RequestMapping("/api/admin/v1/products")
@RequireRole("PLATFORM_ADMIN")
public class ProductReviewController {

    private final CatalogApi catalogApi;
    private final PlatformProductService platformProductService;

    public ProductReviewController(CatalogApi catalogApi, PlatformProductService platformProductService) {
        this.catalogApi = catalogApi;
        this.platformProductService = platformProductService;
    }

    @PostMapping
    public ApiResponse<CatalogApi.ProductView> publish(
            @Valid @RequestBody PlatformProductService.PlatformProductCommand command) {
        return ApiResponse.ok(platformProductService.publish(CurrentUser.requireId(), command));
    }

    @GetMapping
    public ApiResponse<PageResult<CatalogApi.ProductSummary>> list(
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false) UUID merchantId,
            @RequestParam(required = false) UUID categoryId,
            // 默认按类目子树检索；显式传 false 可精确匹配该类目
            @RequestParam(defaultValue = "true") boolean includeDescendants,
            @RequestParam(required = false) String status,
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "20") int size) {
        String filter = status == null || status.isBlank() ? "PENDING" : status;
        if ("ALL".equalsIgnoreCase(filter)) {
            filter = null;
        }
        return ApiResponse.ok(catalogApi.searchForReview(keyword, merchantId, categoryId, filter,
                includeDescendants, page, size));
    }

    @PostMapping("/{spuId}:approve")
    public ApiResponse<CatalogApi.ProductView> approve(@PathVariable UUID spuId) {
        return ApiResponse.ok(catalogApi.approveProduct(spuId, CurrentUser.requireId()));
    }

    @PostMapping("/{spuId}:reject")
    public ApiResponse<CatalogApi.ProductView> reject(@PathVariable UUID spuId,
                                                      @Valid @RequestBody ReviewRequest request) {
        return ApiResponse.ok(catalogApi.rejectProduct(spuId, CurrentUser.requireId(), request.reason()));
    }

    public record ReviewRequest(@NotBlank @Size(max = 500) String reason) {
    }
}
