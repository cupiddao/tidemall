package com.tidemall.app.mobile.web;

import com.tidemall.catalog.api.CatalogApi;
import com.tidemall.common.core.PageResult;
import com.tidemall.common.web.ApiResponse;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/app/v1")
public class CatalogController {

    private final CatalogApi catalogApi;

    public CatalogController(CatalogApi catalogApi) {
        this.catalogApi = catalogApi;
    }

    @GetMapping("/categories")
    public ApiResponse<List<CatalogApi.CategoryNode>> categories() {
        return ApiResponse.ok(catalogApi.publicCategoryTree());
    }

    @GetMapping("/products")
    public ApiResponse<PageResult<CatalogApi.ProductSummary>> products(
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false) UUID categoryId,
            // 默认按类目子树检索；显式传 false 可精确匹配该类目
            @RequestParam(defaultValue = "true") boolean includeDescendants,
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "20") int size) {
        return ApiResponse.ok(catalogApi.searchPublic(keyword, categoryId, includeDescendants, page, size));
    }

    @GetMapping("/products/{spuId}")
    public ApiResponse<CatalogApi.ProductDetail> product(@PathVariable UUID spuId) {
        return ApiResponse.ok(catalogApi.getPublicProduct(spuId));
    }
}
