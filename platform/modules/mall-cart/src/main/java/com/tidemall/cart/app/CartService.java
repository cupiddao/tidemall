package com.tidemall.cart.app;

import com.tidemall.cart.api.CartApi;
import com.tidemall.cart.api.CartErrorCode;
import com.tidemall.cart.domain.CartItem;
import com.tidemall.cart.domain.CartRepository;
import com.tidemall.catalog.api.CatalogApi;
import com.tidemall.common.core.BizException;
import com.tidemall.common.core.CommonErrorCode;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

@Service
public class CartService implements CartApi {

    private final CartRepository carts;
    private final CatalogApi catalogApi;

    public CartService(CartRepository carts, CatalogApi catalogApi) {
        this.carts = carts;
        this.catalogApi = catalogApi;
    }

    @Override
    public CartView get(UUID buyerId) {
        requireBuyer(buyerId);
        return toView(buyerId, carts.findByBuyerIdOrderByCreatedAtDesc(buyerId));
    }

    @Override
    @Transactional
    public CartView add(UUID buyerId, AddItem command) {
        requireBuyer(buyerId);
        if (command == null || command.skuId() == null || command.qty() < 1 || command.qty() > CartItem.MAX_QTY) {
            throw new BizException(CartErrorCode.CART_QTY_INVALID, "invalid skuId or quantity");
        }
        CatalogApi.SkuSnapshot sku = catalogApi.findSkuSnapshot(command.skuId())
                .orElseThrow(() -> new BizException(CartErrorCode.CART_SKU_UNAVAILABLE, "sku not found"));
        if (!isAvailable(sku)) {
            throw new BizException(CartErrorCode.CART_SKU_UNAVAILABLE, "sku is not available");
        }
        CartItem item = carts.findByBuyerIdAndSkuId(buyerId, command.skuId())
                .map(existing -> {
                    existing.addQuantity(command.qty());
                    return existing;
                })
                .orElseGet(() -> CartItem.create(buyerId, command.skuId(), command.qty()));
        carts.save(item);
        return get(buyerId);
    }

    @Override
    @Transactional
    public CartView updateQuantity(UUID buyerId, UUID itemId, int qty) {
        requireBuyer(buyerId);
        if (qty < 0) {
            throw new BizException(CartErrorCode.CART_QTY_INVALID, "quantity must not be negative");
        }
        CartItem item = requireItem(buyerId, itemId);
        if (qty == 0) {
            carts.delete(item);
        } else {
            item.changeQty(qty);
        }
        return get(buyerId);
    }

    @Override
    @Transactional
    public CartView remove(UUID buyerId, UUID itemId) {
        requireBuyer(buyerId);
        carts.delete(requireItem(buyerId, itemId));
        return get(buyerId);
    }

    @Override
    @Transactional
    public CartView select(UUID buyerId, UUID itemId, boolean selected) {
        requireBuyer(buyerId);
        requireItem(buyerId, itemId).select(selected);
        return get(buyerId);
    }

    private CartItem requireItem(UUID buyerId, UUID itemId) {
        if (itemId == null) {
            throw new BizException(CommonErrorCode.VALIDATION_FAILED, "itemId is required");
        }
        return carts.findByIdAndBuyerId(itemId, buyerId)
                .orElseThrow(() -> new BizException(CartErrorCode.CART_ITEM_NOT_FOUND, "cart item not found"));
    }

    private CartView toView(UUID buyerId, List<CartItem> items) {
        List<CartItemView> views = new ArrayList<>(items.size());
        long subtotal = 0;
        int quantity = 0;
        for (CartItem item : items) {
            Optional<CatalogApi.SkuSnapshot> snapshot = catalogApi.findSkuSnapshot(item.getSkuId());
            boolean available = snapshot.map(CartService::isAvailable).orElse(false);
            long price = snapshot.map(CatalogApi.SkuSnapshot::priceMinor).orElse(0L);
            long amount = available ? price * item.getQty() : 0L;
            if (item.isSelected() && available) {
                subtotal += amount;
            }
            quantity += item.getQty();
            String reason = available ? null : "商品已下架或暂不可售";
            views.add(new CartItemView(
                    item.getId(),
                    item.getSkuId(),
                    snapshot.map(CatalogApi.SkuSnapshot::spuId).orElse(null),
                    snapshot.map(CatalogApi.SkuSnapshot::merchantId).orElse(null),
                    snapshot.map(CatalogApi.SkuSnapshot::spuTitle).orElse(null),
                    snapshot.map(CatalogApi.SkuSnapshot::skuTitle).orElse(null),
                    snapshot.map(CatalogApi.SkuSnapshot::skuAttrs).orElse(Map.of()),
                    snapshot.map(CatalogApi.SkuSnapshot::imageUrl).orElse(null),
                    price,
                    item.getQty(),
                    item.isSelected(),
                    available,
                    reason,
                    amount));
        }
        return new CartView(buyerId, List.copyOf(views), subtotal, quantity);
    }

    private static boolean isAvailable(CatalogApi.SkuSnapshot sku) {
        return "ON_SALE".equals(sku.spuStatus()) && "ACTIVE".equals(sku.skuStatus());
    }

    private static void requireBuyer(UUID buyerId) {
        if (buyerId == null) {
            throw new BizException(CommonErrorCode.VALIDATION_FAILED, "buyerId is required");
        }
    }
}
