package com.tidemall.inventory.api;

import com.tidemall.common.core.ErrorCode;

public enum InventoryErrorCode implements ErrorCode {

    STOCK_NOT_FOUND(404),
    STOCK_QUANTITY_INVALID(400),
    STOCK_INSUFFICIENT(409);

    private final int httpStatus;

    InventoryErrorCode(int httpStatus) {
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
