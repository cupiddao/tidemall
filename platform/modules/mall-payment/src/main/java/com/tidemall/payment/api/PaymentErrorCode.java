package com.tidemall.payment.api;

import com.tidemall.common.core.ErrorCode;

public enum PaymentErrorCode implements ErrorCode {

    PAYMENT_NOT_FOUND(404),
    PAYMENT_ORDER_NOT_PAYABLE(409),
    PAYMENT_EXPIRED(409),
    PAYMENT_AMOUNT_MISMATCH(409),
    PAYMENT_EVENT_INVALID(400),
    PAYMENT_RECON_DATE_INVALID(400),
    PAYMENT_NOT_REFUNDABLE(409),
    PAYMENT_RATE_CHANGE_BLOCKED(409),
    PAYMENT_UNAVAILABLE(503);

    private final int httpStatus;

    PaymentErrorCode(int httpStatus) {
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
