package com.tidemall.fulfillment.api;

import com.tidemall.common.core.ErrorCode;

public enum FulfillmentErrorCode implements ErrorCode {

    SHIPMENT_NOT_FOUND(404),
    SHIPMENT_INVALID(400),
    SHIPMENT_ORDER_NOT_SHIPPABLE(409);

    private final int httpStatus;

    FulfillmentErrorCode(int httpStatus) {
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
