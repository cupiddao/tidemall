package com.tidemall.inventory.domain;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface StockRepository {

    Optional<Stock> findById(UUID skuId);

    List<Stock> findBySkuIdIn(Collection<UUID> skuIds);

    int upsertAvailable(UUID skuId, int available);

    int reserve(UUID skuId, int quantity);

    int release(UUID skuId, int quantity);

    int commitReserved(UUID skuId, int quantity);
}
