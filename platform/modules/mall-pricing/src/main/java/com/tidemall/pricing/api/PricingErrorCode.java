package com.tidemall.pricing.api;

import com.tidemall.common.core.ErrorCode;

public enum PricingErrorCode implements ErrorCode {

    PRICING_ITEMS_EMPTY(400),
    PRICING_ITEM_INVALID(400),
    PRICING_SKU_UNAVAILABLE(409),
    PRICING_MULTI_MERCHANT(409),
    PRICING_MERCHANT_INACTIVE(409),
    PRICING_AMOUNT_OVERFLOW(400);

    private final int httpStatus;

    PricingErrorCode(int httpStatus) {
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
