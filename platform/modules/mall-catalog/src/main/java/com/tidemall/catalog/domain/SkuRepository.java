package com.tidemall.catalog.domain;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface SkuRepository {

    Optional<Sku> findById(UUID id);

    List<Sku> findBySpuId(UUID spuId);

    List<Sku> findBySpuIdIn(Collection<UUID> spuIds);

    Sku save(Sku sku);
}
