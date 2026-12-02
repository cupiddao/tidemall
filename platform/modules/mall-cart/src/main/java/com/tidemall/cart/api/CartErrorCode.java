package com.tidemall.cart.api;

import com.tidemall.common.core.ErrorCode;

public enum CartErrorCode implements ErrorCode {

    CART_ITEM_NOT_FOUND(404),
    CART_QTY_INVALID(400),
    CART_SKU_UNAVAILABLE(409);

    private final int httpStatus;

    CartErrorCode(int httpStatus) {
        this.httpStatus = httpStatus;
    }

    @Override
    public String code() {
        return name();
    }

    @Override
    public int httpStatus() {
        return httpStatus;
    }
}
