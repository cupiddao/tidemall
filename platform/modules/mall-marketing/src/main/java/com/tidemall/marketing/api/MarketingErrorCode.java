package com.tidemall.marketing.api;

import com.tidemall.common.core.ErrorCode;

public enum MarketingErrorCode implements ErrorCode {

    MARKETING_COUPON_NOT_FOUND(404),
    MARKETING_COUPON_INACTIVE(409),
    MARKETING_COUPON_SOLD_OUT(409),
    MARKETING_COUPON_ALREADY_CLAIMED(409),
    MARKETING_COUPON_NOT_CLAIMED(409),
    MARKETING_COUPON_MIN_SPEND(409),
    MARKETING_COUPON_MERCHANT_MISMATCH(409),
    MARKETING_COUPON_INVALID(400),
    MARKETING_ITEM_INVALID(400),
    MARKETING_TIME_INVALID(400),
    MARKETING_FLASH_SOLD_OUT(409);

    private final int httpStatus;

    MarketingErrorCode(int httpStatus) {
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
