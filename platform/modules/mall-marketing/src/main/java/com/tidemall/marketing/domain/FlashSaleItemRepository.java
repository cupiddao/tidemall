package com.tidemall.marketing.domain;

import java.util.List;
import java.util.UUID;

public interface FlashSaleItemRepository {
    FlashSaleItem save(FlashSaleItem item);

    default List<FlashSaleItem> saveItems(List<FlashSaleItem> items) {
        return items.stream().map(this::save).toList();
    }

    List<FlashSaleItem> findBySaleIdOrderBySortAsc(UUID saleId);

    List<FlashSaleItem> findBySaleIdInAndSkuIdOrderBySalePriceMinorAsc(List<UUID> saleIds, UUID skuId);

    List<FlashSaleItem> findBySkuIdOrderBySalePriceMinorAsc(UUID skuId);

    int reserve(UUID itemId, int qty);

    int release(UUID itemId, int qty);
}
