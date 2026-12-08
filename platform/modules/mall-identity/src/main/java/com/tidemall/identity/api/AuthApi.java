package com.tidemall.identity.api;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

public interface AuthApi {

    NonceResponse requestNonce(String address, long chainId);

    TokenResponse verify(VerifyRequest request);

    TokenResponse refresh(String refreshToken, String deviceId);

    void logout(String refreshToken);

    record NonceRequest(@NotBlank String address, long chainId) {
    }

    record NonceResponse(String nonce, String message, Instant expiresAt) {
    }

    record VerifyRequest(
            @NotBlank String address,
            long chainId,
            @NotBlank String signature,
            @NotBlank String nonce,
            @Size(max = 16) String inviteCode,
            String deviceId) {
    }

    record TokenResponse(String accessToken, String refreshToken, long expiresInSeconds,
                         UserView user, boolean mustChangePassword) {
    }

    record UserView(UUID id, Long userNo, String wallet, String nickname, String avatarUrl, List<String> roles) {
    }
}
