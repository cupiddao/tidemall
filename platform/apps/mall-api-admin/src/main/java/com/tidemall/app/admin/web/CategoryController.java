package com.tidemall.app.admin.web;

import com.tidemall.catalog.api.CatalogApi;
import com.tidemall.common.web.ApiResponse;
import com.tidemall.common.security.RequireRole;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/admin/v1/categories")
@RequireRole("PLATFORM_ADMIN")
public class CategoryController {

    private final CatalogApi catalogApi;

    public CategoryController(CatalogApi catalogApi) {
        this.catalogApi = catalogApi;
    }

    @GetMapping
    public ApiResponse<List<CatalogApi.CategoryNode>> tree() {
        return ApiResponse.ok(catalogApi.categoryTree(false));
    }

    @PostMapping
    public ApiResponse<CatalogApi.CategoryNode> create(
            @Valid @RequestBody CatalogApi.CreateCategoryCommand command) {
        return ApiResponse.ok(catalogApi.createCategory(command));
    }

    @PutMapping("/{categoryId}")
    public ApiResponse<CatalogApi.CategoryNode> update(
            @PathVariable UUID categoryId,
            @Valid @RequestBody CatalogApi.UpdateCategoryCommand command) {
        return ApiResponse.ok(catalogApi.updateCategory(categoryId, command));
    }

    @DeleteMapping("/{categoryId}")
    public ApiResponse<Void> delete(@PathVariable UUID categoryId) {
        catalogApi.deleteCategory(categoryId);
        return ApiResponse.ok(null);
    }
}
