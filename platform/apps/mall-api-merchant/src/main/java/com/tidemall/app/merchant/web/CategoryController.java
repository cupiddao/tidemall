package com.tidemall.app.merchant.web;

import com.tidemall.catalog.api.CatalogApi;
import com.tidemall.common.web.ApiResponse;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/merchant/v1/categories")
public class CategoryController {

    private final CatalogApi catalogApi;

    public CategoryController(CatalogApi catalogApi) {
        this.catalogApi = catalogApi;
    }

    @GetMapping
    public ApiResponse<List<CatalogApi.CategoryNode>> tree() {
        return ApiResponse.ok(catalogApi.publicCategoryTree());
    }
}
