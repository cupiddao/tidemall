package com.tidemall.app.admin.web;

import com.tidemall.catalog.api.CatalogApi;
import com.tidemall.inventory.api.InventoryApi;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Map;
import java.util.UUID;

/** 平台自营商品发布：直接以平台商户创建并上架，不需要商户审核流程。 */
@Service
public class PlatformProductService {

    private final CatalogApi catalogApi;
    private final InventoryApi inventoryApi;
    private final UUID platformMerchantId;

    public PlatformProductService(CatalogApi catalogApi, InventoryApi inventoryApi,
                                  @Value("${tidemall.platform.merchant-id:00000000-0000-4000-8000-0000000000aa}")
                                  UUID platformMerchantId) {
        this.catalogApi = catalogApi;
        this.inventoryApi = inventoryApi;
        this.platformMerchantId = platformMerchantId;
    }

    public CatalogApi.ProductView get(UUID spuId) {
        return catalogApi.getForMerchant(spuId, platformMerchantId);
    }

    @Transactional
    public CatalogApi.ProductView update(UUID reviewerId, UUID spuId,
                                         @Valid PlatformProductCommand command) {
        CatalogApi.ProductView current = catalogApi.getForMerchant(spuId, platformMerchantId);
        boolean wasOnSale = "ON_SALE".equals(current.status());
        if (wasOnSale) {
            catalogApi.takeOffSale(spuId, platformMerchantId);
        }
        CatalogApi.SkuView sku = current.skus().stream().findFirst()
                .orElseThrow(() -> new com.tidemall.common.core.BizException(
                        com.tidemall.common.core.CommonErrorCode.VALIDATION_FAILED, "商品缺少 SKU"));
        CatalogApi.SkuInput input = new CatalogApi.SkuInput(sku.id(), sku.skuCode(),
                command.skuTitle() == null || command.skuTitle().isBlank() ? sku.title() : command.skuTitle(),
                sku.attrs(), command.coverUrl(), command.priceMinor(), null, null);
        CatalogApi.ProductView updated = catalogApi.updateProduct(spuId, platformMerchantId,
                new CatalogApi.UpdateProductCommand(command.categoryId(), command.title(), command.subtitle(),
                        command.description(), command.coverUrl(), current.attrs(), List.of(input)));
        inventoryApi.setAvailable(sku.id(), command.stock());
        if (wasOnSale) {
            catalogApi.submitForReview(spuId, platformMerchantId);
            return catalogApi.approveProduct(spuId, reviewerId);
        }
        return updated;
    }

    public CatalogApi.ProductView publish(UUID reviewerId, @Valid PlatformProductCommand command) {
        CatalogApi.SkuInput sku = new CatalogApi.SkuInput(UUID.randomUUID(),
                "SKU-" + UUID.randomUUID().toString().substring(0, 8),
                command.skuTitle() == null || command.skuTitle().isBlank() ? "默认规格" : command.skuTitle(),
                Map.of(), command.coverUrl(), command.priceMinor(), null, command.stock());
        CatalogApi.ProductView created = catalogApi.createProduct(new CatalogApi.CreateProductCommand(
                platformMerchantId, command.categoryId(), command.title(), command.subtitle(),
                command.description(), command.coverUrl(), Map.of(), List.of(sku)));
        catalogApi.submitForReview(created.id(), platformMerchantId);
        return catalogApi.approveProduct(created.id(), reviewerId);
    }

    public record PlatformProductCommand(
            @NotNull UUID categoryId,
            @NotBlank @Size(max = 120) String title,
            @Size(max = 160) String subtitle,
            @Size(max = 5000) String description,
            @Size(max = 512) String coverUrl,
            @Min(1) long priceMinor,
            @Min(0) int stock,
            @Size(max = 120) String skuTitle) {
    }
}
