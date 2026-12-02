package com.tidemall.inventory.app;

import com.tidemall.common.core.BizException;
import com.tidemall.inventory.api.InventoryApi;
import com.tidemall.inventory.api.InventoryErrorCode;
import com.tidemall.inventory.domain.Stock;
import com.tidemall.inventory.domain.StockRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class InventoryServiceTest {

    @Mock
    private StockRepository stocks;

    private InventoryService service;

    @BeforeEach
    void setUp() {
        service = new InventoryService(stocks);
    }

    @Test
    void setAvailableRejectsNegativeQuantity() {
        assertThatThrownBy(() -> service.setAvailable(UUID.randomUUID(), -1))
                .isInstanceOf(BizException.class)
                .extracting(ex -> ((BizException) ex).errorCode())
                .isEqualTo(InventoryErrorCode.STOCK_QUANTITY_INVALID);
    }

    @Test
    void reserveFailsWhenConditionalUpdateMisses() {
        UUID skuId = UUID.randomUUID();
        when(stocks.reserve(skuId, 5)).thenReturn(0);

        assertThatThrownBy(() -> service.reserve(skuId, 5))
                .isInstanceOf(BizException.class)
                .extracting(ex -> ((BizException) ex).errorCode())
                .isEqualTo(InventoryErrorCode.STOCK_INSUFFICIENT);
    }

    @Test
    void getManyReturnsOnlyExistingStock() {
        UUID skuId = UUID.randomUUID();
        when(stocks.findBySkuIdIn(List.of(skuId)))
                .thenReturn(List.of(Stock.initialize(skuId, 9)));

        Map<UUID, InventoryApi.StockView> result = service.getMany(List.of(skuId));

        assertThat(result.get(skuId).available()).isEqualTo(9);
        assertThat(result.get(skuId).reserved()).isZero();
    }

    @Test
    void getThrowsWhenStockMissing() {
        UUID skuId = UUID.randomUUID();
        when(stocks.findById(skuId)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.get(skuId))
                .isInstanceOf(BizException.class)
                .extracting(ex -> ((BizException) ex).errorCode())
                .isEqualTo(InventoryErrorCode.STOCK_NOT_FOUND);
    }
}
