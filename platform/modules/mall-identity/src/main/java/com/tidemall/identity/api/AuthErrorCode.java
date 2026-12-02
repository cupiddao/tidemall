package com.tidemall.identity.api;

import com.tidemall.common.core.ErrorCode;

public enum AuthErrorCode implements ErrorCode {

    NONCE_EXPIRED(401),
    WALLET_MISMATCH(401),
    TOKEN_INVALID(401),
    TOKEN_REUSED(401),
    USER_NOT_FOUND(404);

    private final int httpStatus;

    AuthErrorCode(int httpStatus) {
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
