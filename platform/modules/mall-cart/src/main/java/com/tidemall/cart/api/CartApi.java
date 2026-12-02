package com.tidemall.cart.api;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

import java.util.List;
import java.util.Map;
import java.util.UUID;

public interface CartApi {

    CartView get(UUID buyerId);

    CartView add(UUID buyerId, AddItem command);

    CartView updateQuantity(UUID buyerId, UUID itemId, int qty);

    CartView remove(UUID buyerId, UUID itemId);

    CartView select(UUID buyerId, UUID itemId, boolean selected);

    record AddItem(@NotNull UUID skuId, @Min(1) int qty) {
    }

    record CartItemView(UUID id,
                        UUID skuId,
                        UUID spuId,
                        UUID merchantId,
                        String spuTitle,
                        String skuTitle,
                        Map<String, Object> skuAttrs,
                        String imageUrl,
                        long priceMinor,
                        int qty,
                        boolean selected,
                        boolean available,
                        String unavailableReason,
                        long amountMinor) {
    }

    record CartView(UUID buyerId,
                    List<CartItemView> items,
                    long selectedSubtotalMinor,
                    int totalQuantity) {
    }
}
