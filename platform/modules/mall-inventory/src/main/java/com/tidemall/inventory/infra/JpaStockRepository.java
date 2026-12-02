package com.tidemall.inventory.infra;

import com.tidemall.inventory.domain.Stock;
import com.tidemall.inventory.domain.StockRepository;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.Collection;
import java.util.List;
import java.util.UUID;

@Repository
public interface JpaStockRepository extends JpaRepository<Stock, UUID>, StockRepository {

    @Override
    List<Stock> findBySkuIdIn(Collection<UUID> skuIds);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query(value = """
            INSERT INTO inventory.stock (sku_id, available, reserved, version, updated_at)
            VALUES (:skuId, :available, 0, 0, now())
            ON CONFLICT (sku_id)
            DO UPDATE SET available = EXCLUDED.available, updated_at = now()
            """, nativeQuery = true)
    @Override
    int upsertAvailable(@Param("skuId") UUID skuId, @Param("available") int available);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query(value = """
            UPDATE inventory.stock
               SET available = available - :quantity,
                   reserved = reserved + :quantity,
                   updated_at = now()
             WHERE sku_id = :skuId
               AND available >= :quantity
            """, nativeQuery = true)
    @Override
    int reserve(@Param("skuId") UUID skuId, @Param("quantity") int quantity);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query(value = """
            UPDATE inventory.stock
               SET available = available + :quantity,
                   reserved = reserved - :quantity,
                   updated_at = now()
             WHERE sku_id = :skuId
               AND reserved >= :quantity
            """, nativeQuery = true)
    @Override
    int release(@Param("skuId") UUID skuId, @Param("quantity") int quantity);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query(value = """
            UPDATE inventory.stock
               SET reserved = reserved - :quantity,
                   updated_at = now()
             WHERE sku_id = :skuId
               AND reserved >= :quantity
            """, nativeQuery = true)
    @Override
    int commitReserved(@Param("skuId") UUID skuId, @Param("quantity") int quantity);
}
