package com.tidemall.cart.domain;

import com.tidemall.cart.api.CartErrorCode;
import com.tidemall.common.core.BizException;
import com.tidemall.common.persistence.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.util.UUID;

@Entity
@Table(name = "cart_item", schema = "cart")
public class CartItem extends BaseEntity {

    public static final int MAX_QTY = 99;

    @Id
    private UUID id;

    @Column(name = "buyer_id", nullable = false, updatable = false)
    private UUID buyerId;

    @Column(name = "sku_id", nullable = false, updatable = false)
    private UUID skuId;

    @Column(nullable = false)
    private int qty;

    @Column(nullable = false)
    private boolean selected;

    protected CartItem() {
    }

    private CartItem(UUID buyerId, UUID skuId, int qty) {
        this.id = UUID.randomUUID();
        this.buyerId = buyerId;
        this.skuId = skuId;
        this.qty = requireQty(qty);
        this.selected = true;
    }

    public static CartItem create(UUID buyerId, UUID skuId, int qty) {
        return new CartItem(buyerId, skuId, qty);
    }

    public void addQuantity(int delta) {
        long next = (long) qty + delta;
        if (next > MAX_QTY) {
            throw new BizException(CartErrorCode.CART_QTY_INVALID, "quantity must not exceed " + MAX_QTY);
        }
        this.qty = requireQty((int) next);
    }

    public void changeQty(int qty) {
        this.qty = requireQty(qty);
    }

    public void select(boolean selected) {
        this.selected = selected;
    }

    private static int requireQty(int qty) {
        if (qty < 1 || qty > MAX_QTY) {
            throw new BizException(CartErrorCode.CART_QTY_INVALID,
                    "quantity must be between 1 and " + MAX_QTY);
        }
        return qty;
    }

    public UUID getId() {
        return id;
    }

    public UUID getBuyerId() {
        return buyerId;
    }

    public UUID getSkuId() {
        return skuId;
    }

    public int getQty() {
        return qty;
    }

    public boolean isSelected() {
        return selected;
    }
}
