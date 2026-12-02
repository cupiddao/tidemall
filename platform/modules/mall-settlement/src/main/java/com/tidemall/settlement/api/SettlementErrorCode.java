package com.tidemall.settlement.api;

import com.tidemall.common.core.ErrorCode;

public enum SettlementErrorCode implements ErrorCode {

    SETTLEMENT_PAYOUT_NOT_FOUND(404),
    SETTLEMENT_PAYOUT_STATE_INVALID(409),
    SETTLEMENT_BALANCE_INSUFFICIENT(409),
    SETTLEMENT_AMOUNT_INVALID(400);

    private final int httpStatus;

    SettlementErrorCode(int httpStatus) {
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
