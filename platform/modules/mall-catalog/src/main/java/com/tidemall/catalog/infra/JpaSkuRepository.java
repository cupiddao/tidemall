package com.tidemall.catalog.infra;

import com.tidemall.catalog.domain.Sku;
import com.tidemall.catalog.domain.SkuRepository;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.Collection;
import java.util.List;
import java.util.UUID;

@Repository
public interface JpaSkuRepository extends JpaRepository<Sku, UUID>, SkuRepository {

    @Override
    List<Sku> findBySpuId(UUID spuId);

    @Override
    List<Sku> findBySpuIdIn(Collection<UUID> spuIds);
}
