package com.tidemall.order.api;

import com.tidemall.common.core.ErrorCode;

public enum OrderErrorCode implements ErrorCode {

    ORDER_NOT_FOUND(404),
    ORDER_ILLEGAL_STATE(409),
    ORDER_NOT_CANCELLABLE(409),
    ORDER_ITEMS_EMPTY(400),
    ORDER_ITEM_INVALID(400),
    ORDER_ADDRESS_INVALID(400),
    ORDER_IDEMPOTENCY_KEY_REQUIRED(400),
    ORDER_AFTERSALE_NOT_ALLOWED(409),
    ORDER_AFTERSALE_EXISTS(409),
    ORDER_AFTERSALE_NOT_FOUND(404),
    ORDER_AFTERSALE_STATE_INVALID(409),
    ORDER_UNAVAILABLE(503);

    private final int httpStatus;

    OrderErrorCode(int httpStatus) {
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
