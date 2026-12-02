package com.tidemall.cart.domain;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface CartRepository {

    List<CartItem> findByBuyerIdOrderByCreatedAtDesc(UUID buyerId);

    Optional<CartItem> findByIdAndBuyerId(UUID id, UUID buyerId);

    Optional<CartItem> findByBuyerIdAndSkuId(UUID buyerId, UUID skuId);

    CartItem save(CartItem item);

    void delete(CartItem item);
}
