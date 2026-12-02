package com.tidemall.common.security;

import com.tidemall.common.core.ErrorCode;

public enum SecurityErrorCode implements ErrorCode {

    TOKEN_INVALID(401),
    INVALID_SIGNATURE(401),
    ROLE_REQUIRED(403);

    private final int httpStatus;

    SecurityErrorCode(int httpStatus) {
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
