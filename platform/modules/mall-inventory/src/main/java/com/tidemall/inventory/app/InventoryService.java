package com.tidemall.inventory.app;

import com.tidemall.common.core.BizException;
import com.tidemall.common.core.CommonErrorCode;
import com.tidemall.inventory.api.InventoryApi;
import com.tidemall.inventory.api.InventoryErrorCode;
import com.tidemall.inventory.domain.Stock;
import com.tidemall.inventory.domain.StockRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Service
public class InventoryService implements InventoryApi {

    private final StockRepository stocks;

    public InventoryService(StockRepository stocks) {
        this.stocks = stocks;
    }

    @Override
    @Transactional
    public StockView initialize(UUID skuId, int available) {
        return setAvailable(skuId, available);
    }

    @Override
    @Transactional
    public StockView setAvailable(UUID skuId, int available) {
        requireSkuId(skuId);
        if (available < 0) {
            throw new BizException(InventoryErrorCode.STOCK_QUANTITY_INVALID, "available stock must not be negative");
        }
        stocks.upsertAvailable(skuId, available);
        return get(skuId);
    }

    @Override
    public StockView get(UUID skuId) {
        requireSkuId(skuId);
        return stocks.findById(skuId)
                .map(InventoryService::toView)
                .orElseThrow(() -> new BizException(InventoryErrorCode.STOCK_NOT_FOUND, "stock not found"));
    }

    @Override
    public Map<UUID, StockView> getMany(List<UUID> skuIds) {
        if (skuIds == null || skuIds.isEmpty()) {
            return Map.of();
        }
        Map<UUID, StockView> result = new LinkedHashMap<>();
        for (Stock stock : stocks.findBySkuIdIn(skuIds)) {
            result.put(stock.getSkuId(), toView(stock));
        }
        return Map.copyOf(result);
    }

    @Override
    @Transactional
    public void reserve(UUID skuId, int quantity) {
        requireSkuId(skuId);
        requireQuantity(quantity);
        if (stocks.reserve(skuId, quantity) == 0) {
            throw new BizException(InventoryErrorCode.STOCK_INSUFFICIENT, "insufficient available stock");
        }
    }

    @Override
    @Transactional
    public void release(UUID skuId, int quantity) {
        requireSkuId(skuId);
        requireQuantity(quantity);
        if (stocks.release(skuId, quantity) == 0) {
            throw new BizException(InventoryErrorCode.STOCK_INSUFFICIENT, "insufficient reserved stock");
        }
    }

    @Override
    @Transactional
    public void commitReserved(UUID skuId, int quantity) {
        requireSkuId(skuId);
        requireQuantity(quantity);
        if (stocks.commitReserved(skuId, quantity) == 0) {
            throw new BizException(InventoryErrorCode.STOCK_INSUFFICIENT, "insufficient reserved stock");
        }
    }

    private static StockView toView(Stock stock) {
        return new StockView(stock.getSkuId(), stock.getAvailable(), stock.getReserved());
    }

    private static void requireSkuId(UUID skuId) {
        if (skuId == null) {
            throw new BizException(CommonErrorCode.VALIDATION_FAILED, "skuId is required");
        }
    }

    private static void requireQuantity(int quantity) {
        if (quantity <= 0) {
            throw new BizException(InventoryErrorCode.STOCK_QUANTITY_INVALID, "quantity must be positive");
        }
    }
}
