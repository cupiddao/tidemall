package com.tidemall.app.merchant.web;

import com.tidemall.catalog.api.CatalogApi;
import com.tidemall.common.web.ApiResponse;
import com.tidemall.inventory.api.InventoryApi;
import com.tidemall.merchant.api.MerchantApi;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

@RestController
@RequestMapping("/api/merchant/v1/skus")
public class StockController {

    private final InventoryApi inventoryApi;
    private final CatalogApi catalogApi;
    private final MerchantApi merchantApi;
    private final MerchantScope merchantScope;

    public StockController(InventoryApi inventoryApi, CatalogApi catalogApi,
                           MerchantApi merchantApi, MerchantScope merchantScope) {
        this.inventoryApi = inventoryApi;
        this.catalogApi = catalogApi;
        this.merchantApi = merchantApi;
        this.merchantScope = merchantScope;
    }

    @GetMapping("/{skuId}/stock")
    public ApiResponse<InventoryApi.StockView> get(
            @RequestHeader(name = "X-Merchant-Id", required = false) String merchantIdHeader,
            @PathVariable UUID skuId) {
        UUID merchantId = merchantScope.require(merchantIdHeader);
        catalogApi.requireSkuOwnership(skuId, merchantId);
        return ApiResponse.ok(inventoryApi.get(skuId));
    }

    @PutMapping("/{skuId}/stock")
    public ApiResponse<InventoryApi.StockView> set(
            @RequestHeader(name = "X-Merchant-Id", required = false) String merchantIdHeader,
            @PathVariable UUID skuId,
            @Valid @RequestBody SetStockRequest request) {
        UUID merchantId = merchantScope.require(merchantIdHeader);
        merchantApi.requireActive(merchantId);
        catalogApi.requireSkuOwnership(skuId, merchantId);
        return ApiResponse.ok(inventoryApi.setAvailable(skuId, request.available()));
    }

    public record SetStockRequest(@NotNull @Min(0) Integer available) {
    }
}
