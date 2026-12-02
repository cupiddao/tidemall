package com.tidemall.catalog.api;

import com.tidemall.common.core.PageResult;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

public interface CatalogApi {

    CategoryNode createCategory(CreateCategoryCommand command);

    CategoryNode updateCategory(UUID categoryId, UpdateCategoryCommand command);

    void deleteCategory(UUID categoryId);

    List<CategoryNode> categoryTree(boolean activeOnly);

    ProductView createProduct(CreateProductCommand command);

    ProductView updateProduct(UUID spuId, UUID merchantId, UpdateProductCommand command);

    ProductView getForMerchant(UUID spuId, UUID merchantId);

    PageResult<ProductSummary> listForMerchant(UUID merchantId, String status, int page, int size);

    ProductView submitForReview(UUID spuId, UUID merchantId);

    ProductView takeOffSale(UUID spuId, UUID merchantId);

    PageResult<ProductSummary> listForReview(String status, int page, int size);

    /**
     * 兼容旧调用：默认按类目子树（含所有子孙类目）检索。
     */
    default PageResult<ProductSummary> searchForReview(String keyword, UUID merchantId, UUID categoryId,
                                                       String status, int page, int size) {
        return searchForReview(keyword, merchantId, categoryId, status, true, page, size);
    }

    /**
     * 后台商品检索。
     *
     * @param includeDescendants true 时按类目子树匹配（category.id = :categoryId OR path LIKE :path || '/%'），
     *                           false 时仅精确匹配该categoryId
     */
    PageResult<ProductSummary> searchForReview(String keyword, UUID merchantId, UUID categoryId,
                                               String status, boolean includeDescendants, int page, int size);

    ProductView approveProduct(UUID spuId, UUID reviewerId);

    ProductView rejectProduct(UUID spuId, UUID reviewerId, String reason);

    List<CategoryNode> publicCategoryTree();

    /**
     * 兼容旧调用：默认按类目子树（含所有子孙类目）检索。
     */
    default PageResult<ProductSummary> searchPublic(String keyword, UUID categoryId, int page, int size) {
        return searchPublic(keyword, categoryId, true, page, size);
    }

    /**
     * 公共商品搜索。
     *
     * @param includeDescendants true 时按类目子树匹配（category.id = :categoryId OR path LIKE :path || '/%'），
     *                           false 时仅精确匹配该categoryId
     */
    PageResult<ProductSummary> searchPublic(String keyword, UUID categoryId, boolean includeDescendants,
                                            int page, int size);

    ProductDetail getPublicProduct(UUID spuId);

    UUID categoryId(UUID spuId);

    List<ProductSummary> getPublicProducts(List<UUID> spuIds);

    void requireSkuOwnership(UUID skuId, UUID merchantId);

    SkuSnapshot getSkuSnapshot(UUID skuId);

    Optional<SkuSnapshot> findSkuSnapshot(UUID skuId);

    record CategoryNode(
            UUID id,
            UUID parentId,
            String name,
            String iconUrl,
            int sort,
            int level,
            String status,
            List<CategoryNode> children) {
    }

    record CreateCategoryCommand(UUID parentId,
                                 @NotBlank @Size(max = 64) String name,
                                 @Size(max = 512) String iconUrl,
                                 Integer sort) {
    }

    record UpdateCategoryCommand(@Size(max = 64) String name,
                                 @Size(max = 512) String iconUrl,
                                 Integer sort,
                                 String status) {
    }

    record SkuInput(UUID id,
                    @NotBlank @Size(max = 64) String skuCode,
                    @NotBlank @Size(max = 120) String title,
                    Map<String, Object> attrs,
                    @Size(max = 512) String imageUrl,
                    @Min(1) long priceMinor,
                    Long originalPriceMinor,
                    @Min(0) Integer initialStock) {
    }

    record CreateProductCommand(UUID merchantId,
                                UUID categoryId,
                                @NotBlank @Size(max = 120) String title,
                                @Size(max = 160) String subtitle,
                                @Size(max = 5000) String description,
                                @Size(max = 512) String coverUrl,
                                Map<String, Object> attrs,
                                @Valid List<SkuInput> skus) {
    }

    record UpdateProductCommand(UUID categoryId,
                                @Size(max = 120) String title,
                                @Size(max = 160) String subtitle,
                                @Size(max = 5000) String description,
                                @Size(max = 512) String coverUrl,
                                Map<String, Object> attrs,
                                @Valid List<SkuInput> skus) {
    }

    record SkuView(UUID id,
                   String skuCode,
                   String title,
                   Map<String, Object> attrs,
                   String imageUrl,
                   long priceMinor,
                   Long originalPriceMinor,
                   String status,
                   int available) {
    }

    record SkuSnapshot(UUID skuId,
                       UUID spuId,
                       UUID merchantId,
                       String spuTitle,
                       String skuTitle,
                       Map<String, Object> skuAttrs,
                       String imageUrl,
                       long priceMinor,
                       Long originalPriceMinor,
                       String skuStatus,
                       String spuStatus) {
    }

    record ProductSummary(UUID id,
                          UUID merchantId,
                          UUID categoryId,
                          String title,
                          String subtitle,
                          String coverUrl,
                          long minPriceMinor,
                          String status,
                          Instant createdAt) {
    }

    record ProductView(UUID id,
                       UUID merchantId,
                       UUID categoryId,
                       String title,
                       String subtitle,
                       String description,
                       String coverUrl,
                       String status,
                       Map<String, Object> attrs,
                       String rejectReason,
                       List<SkuView> skus,
                       Instant createdAt,
                       Instant updatedAt) {
    }

    record ProductDetail(UUID id,
                         UUID merchantId,
                         String merchantName,
                         UUID categoryId,
                         String title,
                         String subtitle,
                         String description,
                         String coverUrl,
                         Map<String, Object> attrs,
                         List<SkuView> skus,
                         Instant createdAt) {
    }
}
