package com.tidemall.app.merchant.web;

import com.tidemall.catalog.api.CatalogApi;
import com.tidemall.common.core.PageResult;
import com.tidemall.common.web.ApiResponse;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;
import java.util.UUID;

@RestController
@RequestMapping("/api/merchant/v1/products")
public class ProductController {

    private final CatalogApi catalogApi;
    private final MerchantScope merchantScope;

    public ProductController(CatalogApi catalogApi, MerchantScope merchantScope) {
        this.catalogApi = catalogApi;
        this.merchantScope = merchantScope;
    }

    @GetMapping
    public ApiResponse<PageResult<CatalogApi.ProductSummary>> list(
            @RequestHeader(name = "X-Merchant-Id", required = false) String merchantIdHeader,
            @RequestParam(required = false) String status,
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "20") int size) {
        UUID merchantId = merchantScope.require(merchantIdHeader);
        return ApiResponse.ok(catalogApi.listForMerchant(merchantId, status, page, size));
    }

    @GetMapping("/{spuId}")
    public ApiResponse<CatalogApi.ProductView> detail(
            @RequestHeader(name = "X-Merchant-Id", required = false) String merchantIdHeader,
            @PathVariable UUID spuId) {
        UUID merchantId = merchantScope.require(merchantIdHeader);
        return ApiResponse.ok(catalogApi.getForMerchant(spuId, merchantId));
    }

    @PostMapping
    public ApiResponse<CatalogApi.ProductView> create(
            @RequestHeader(name = "X-Merchant-Id", required = false) String merchantIdHeader,
            @Valid @RequestBody CreateProductRequest request) {
        UUID merchantId = merchantScope.require(merchantIdHeader);
        CatalogApi.CreateProductCommand command = new CatalogApi.CreateProductCommand(
                merchantId, request.categoryId(), request.title(), request.subtitle(),
                request.description(), request.coverUrl(), request.attrs(), request.skus());
        return ApiResponse.ok(catalogApi.createProduct(command));
    }

    @PutMapping("/{spuId}")
    public ApiResponse<CatalogApi.ProductView> update(
            @RequestHeader(name = "X-Merchant-Id", required = false) String merchantIdHeader,
            @PathVariable UUID spuId,
            @Valid @RequestBody UpdateProductRequest request) {
        UUID merchantId = merchantScope.require(merchantIdHeader);
        CatalogApi.UpdateProductCommand command = new CatalogApi.UpdateProductCommand(
                request.categoryId(), request.title(), request.subtitle(), request.description(),
                request.coverUrl(), request.attrs(), request.skus());
        return ApiResponse.ok(catalogApi.updateProduct(spuId, merchantId, command));
    }

    @PostMapping("/{spuId}:submit")
    public ApiResponse<CatalogApi.ProductView> submit(
            @RequestHeader(name = "X-Merchant-Id", required = false) String merchantIdHeader,
            @PathVariable UUID spuId) {
        UUID merchantId = merchantScope.require(merchantIdHeader);
        return ApiResponse.ok(catalogApi.submitForReview(spuId, merchantId));
    }

    @PostMapping("/{spuId}:off-sale")
    public ApiResponse<CatalogApi.ProductView> takeOffSale(
            @RequestHeader(name = "X-Merchant-Id", required = false) String merchantIdHeader,
            @PathVariable UUID spuId) {
        UUID merchantId = merchantScope.require(merchantIdHeader);
        return ApiResponse.ok(catalogApi.takeOffSale(spuId, merchantId));
    }

    public record CreateProductRequest(
            UUID categoryId,
            @NotBlank @Size(max = 120) String title,
            @Size(max = 160) String subtitle,
            @Size(max = 5000) String description,
            @Size(max = 512) String coverUrl,
            Map<String, Object> attrs,
            @Valid List<CatalogApi.SkuInput> skus) {
    }

    public record UpdateProductRequest(
            UUID categoryId,
            @Size(max = 120) String title,
            @Size(max = 160) String subtitle,
            @Size(max = 5000) String description,
            @Size(max = 512) String coverUrl,
            Map<String, Object> attrs,
            @Valid List<CatalogApi.SkuInput> skus) {
    }
}
