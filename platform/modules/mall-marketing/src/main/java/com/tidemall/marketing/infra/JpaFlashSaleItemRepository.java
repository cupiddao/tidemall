package com.tidemall.marketing.infra;

import com.tidemall.marketing.domain.FlashSaleItem;
import com.tidemall.marketing.domain.FlashSaleItemRepository;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.UUID;

@Repository
public interface JpaFlashSaleItemRepository extends JpaRepository<FlashSaleItem, UUID>, FlashSaleItemRepository {
    @Override
    List<FlashSaleItem> findBySaleIdOrderBySortAsc(UUID saleId);

    @Override
    List<FlashSaleItem> findBySaleIdInAndSkuIdOrderBySalePriceMinorAsc(List<UUID> saleIds, UUID skuId);

    @Override
    List<FlashSaleItem> findBySkuIdOrderBySalePriceMinorAsc(UUID skuId);

    @Override
    @Modifying
    @Query("update FlashSaleItem i set i.sold = i.sold + :qty "
            + "where i.id = :itemId and i.stock - i.sold >= :qty")
    int reserve(@Param("itemId") UUID itemId, @Param("qty") int qty);

    @Override
    @Modifying
    @Query("update FlashSaleItem i set i.sold = i.sold - :qty where i.id = :itemId and i.sold >= :qty")
    int release(@Param("itemId") UUID itemId, @Param("qty") int qty);
}
