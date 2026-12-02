package com.tidemall.merchant.api;

import com.tidemall.common.core.ErrorCode;

public enum MerchantErrorCode implements ErrorCode {

    MERCHANT_NOT_FOUND(404),
    MERCHANT_SCOPE_DENIED(403),
    MERCHANT_STATUS_INVALID(409),
    MERCHANT_ALREADY_EXISTS(409),
    MERCHANT_SLUG_TAKEN(409),
    MERCHANT_PAYOUT_TAKEN(409),
    MERCHANT_INACTIVE(409),
    MERCHANT_REVIEW_REASON_REQUIRED(400),
    MERCHANT_PAYOUT_ADDRESS_INVALID(400),
    MERCHANT_PAYOUT_CHANGE_BLOCKED(409),
    MERCHANT_PAYOUT_SIGNATURE_INVALID(401),
    MERCHANT_PAYOUT_SIGNATURE_EXPIRED(400);

    private final int httpStatus;

    MerchantErrorCode(int httpStatus) {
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
