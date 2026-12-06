package com.tidemall.identity.api;

import com.tidemall.common.core.ErrorCode;

public enum AuthErrorCode implements ErrorCode {

    NONCE_EXPIRED(401),
    WALLET_MISMATCH(401),
    TOKEN_INVALID(401),
    TOKEN_REUSED(401),
    INVALID_CREDENTIALS(401),
    ACCOUNT_DISABLED(403),
    ACCOUNT_LOCKED(423),
    LOGIN_NAME_TAKEN(409),
    PAYMENT_PASSWORD_NOT_SET(409),
    PAYMENT_PASSWORD_ALREADY_SET(409),
    INVALID_PAYMENT_PASSWORD(422),
    PAYMENT_PASSWORD_LOCKED(423),
    MFA_ALREADY_ENABLED(409),
    MFA_NOT_ENABLED(409),
    MFA_NOT_SETUP(409),
    MFA_CODE_INVALID(422),
    MFA_CHALLENGE_INVALID(401),
    MFA_LOCKED(423),
    MFA_REQUIRED(403),
    INVITE_CODE_INVALID(422),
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
