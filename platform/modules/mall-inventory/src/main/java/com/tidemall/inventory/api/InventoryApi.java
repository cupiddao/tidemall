package com.tidemall.inventory.api;

import java.util.List;
import java.util.Map;
import java.util.UUID;

public interface InventoryApi {

    StockView initialize(UUID skuId, int available);

    StockView setAvailable(UUID skuId, int available);

    StockView get(UUID skuId);

    Map<UUID, StockView> getMany(List<UUID> skuIds);

    void reserve(UUID skuId, int quantity);

    void release(UUID skuId, int quantity);

    void commitReserved(UUID skuId, int quantity);

    record StockView(UUID skuId, int available, int reserved) {
    }
}
