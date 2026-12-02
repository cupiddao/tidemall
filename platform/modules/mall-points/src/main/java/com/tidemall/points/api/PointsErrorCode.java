package com.tidemall.points.api;

import com.tidemall.common.core.ErrorCode;

public enum PointsErrorCode implements ErrorCode {

    POINTS_PRODUCT_NOT_FOUND(404),
    POINTS_PRODUCT_INACTIVE(409),
    POINTS_PRODUCT_SOLD_OUT(409),
    POINTS_INSUFFICIENT(409),
    POINTS_LIMIT_REACHED(409),
    POINTS_USER_NOT_FOUND(404),
    POINTS_STATUS_INVALID(400);

    private final int httpStatus;

    PointsErrorCode(int httpStatus) {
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
