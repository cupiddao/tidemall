package com.tidemall.cart.app;

import com.tidemall.cart.api.CartApi;
import com.tidemall.cart.api.CartErrorCode;
import com.tidemall.cart.domain.CartItem;
import com.tidemall.cart.domain.CartRepository;
import com.tidemall.catalog.api.CatalogApi;
import com.tidemall.common.core.BizException;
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
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class CartServiceTest {

    @Mock
    private CartRepository carts;

    @Mock
    private CatalogApi catalogApi;

    private CartService service;

    @BeforeEach
    void setUp() {
        service = new CartService(carts, catalogApi);
    }

    @Test
    void addCreatesNewCartItem() {
        UUID buyerId = UUID.randomUUID();
        UUID skuId = UUID.randomUUID();
        when(catalogApi.findSkuSnapshot(skuId)).thenReturn(Optional.of(snapshot(skuId, 1_000_000L)));
        when(carts.findByBuyerIdAndSkuId(buyerId, skuId)).thenReturn(Optional.empty());
        when(carts.save(any(CartItem.class))).thenAnswer(inv -> inv.getArgument(0));
        when(carts.findByBuyerIdOrderByCreatedAtDesc(buyerId)).thenAnswer(inv -> List.of());

        CartApi.CartView view = service.add(buyerId, new CartApi.AddItem(skuId, 2));

        assertThat(view.items()).isEmpty();
        verify(carts).save(any(CartItem.class));
    }

    @Test
    void addAccumulatesQuantityOnExistingItem() {
        UUID buyerId = UUID.randomUUID();
        UUID skuId = UUID.randomUUID();
        CartItem item = CartItem.create(buyerId, skuId, 2);
        when(catalogApi.findSkuSnapshot(skuId)).thenReturn(Optional.of(snapshot(skuId, 1_000_000L)));
        when(carts.findByBuyerIdAndSkuId(buyerId, skuId)).thenReturn(Optional.of(item));
        when(carts.findByBuyerIdOrderByCreatedAtDesc(buyerId)).thenReturn(List.of(item));

        CartApi.CartView view = service.add(buyerId, new CartApi.AddItem(skuId, 3));

        assertThat(item.getQty()).isEqualTo(5);
        assertThat(view.selectedSubtotalMinor()).isEqualTo(5_000_000L);
        assertThat(view.totalQuantity()).isEqualTo(5);
    }

    @Test
    void addRejectsUnavailableSku() {
        UUID buyerId = UUID.randomUUID();
        UUID skuId = UUID.randomUUID();
        when(catalogApi.findSkuSnapshot(skuId))
                .thenReturn(Optional.of(snapshot(skuId, 1_000_000L, "OFF_SALE", "ACTIVE")));

        assertThatThrownBy(() -> service.add(buyerId, new CartApi.AddItem(skuId, 1)))
                .isInstanceOf(BizException.class)
                .extracting(ex -> ((BizException) ex).errorCode())
                .isEqualTo(CartErrorCode.CART_SKU_UNAVAILABLE);
    }

    @Test
    void updatingToZeroRemovesItem() {
        UUID buyerId = UUID.randomUUID();
        CartItem item = CartItem.create(buyerId, UUID.randomUUID(), 2);
        when(carts.findByIdAndBuyerId(item.getId(), buyerId)).thenReturn(Optional.of(item));
        when(carts.findByBuyerIdOrderByCreatedAtDesc(buyerId)).thenReturn(List.of());

        service.updateQuantity(buyerId, item.getId(), 0);

        verify(carts).delete(item);
    }

    @Test
    void unavailableItemsAreExcludedFromSubtotal() {
        UUID buyerId = UUID.randomUUID();
        UUID skuId = UUID.randomUUID();
        CartItem item = CartItem.create(buyerId, skuId, 2);
        when(carts.findByBuyerIdOrderByCreatedAtDesc(buyerId)).thenReturn(List.of(item));
        when(catalogApi.findSkuSnapshot(skuId)).thenReturn(Optional.empty());

        CartApi.CartView view = service.get(buyerId);

        assertThat(view.items()).hasSize(1);
        assertThat(view.items().getFirst().available()).isFalse();
        assertThat(view.selectedSubtotalMinor()).isZero();
    }

    private static CatalogApi.SkuSnapshot snapshot(UUID skuId, long price) {
        return snapshot(skuId, price, "ON_SALE", "ACTIVE");
    }

    private static CatalogApi.SkuSnapshot snapshot(UUID skuId, long price, String spuStatus, String skuStatus) {
        return new CatalogApi.SkuSnapshot(skuId, UUID.randomUUID(), UUID.randomUUID(), "商品", "规格",
                Map.of(), null, price, null, skuStatus, spuStatus);
    }
}
