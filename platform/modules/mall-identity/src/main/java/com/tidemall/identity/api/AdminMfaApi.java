package com.tidemall.identity.api;

import java.util.List;
import java.util.UUID;

/** 平台管理员 MFA（TOTP + 一次性恢复码）。 */
public interface AdminMfaApi {

    StatusView status(UUID userId);

    boolean isEnabled(UUID userId);

    SetupView setup(UUID userId);

    void confirm(UUID userId, String code);

    void disable(UUID userId, String code);

    Challenge startChallenge(UUID userId);

    AuthApi.TokenResponse verifyChallenge(String mfaToken, String code, String deviceId);

    record StatusView(boolean enabled) {
    }

    record SetupView(String secret, String otpauthUrl, List<String> recoveryCodes) {
    }

    record Challenge(String mfaToken) {
    }
}
