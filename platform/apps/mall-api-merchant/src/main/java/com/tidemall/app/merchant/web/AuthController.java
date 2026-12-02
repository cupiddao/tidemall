package com.tidemall.app.merchant.web;

import com.tidemall.common.web.ApiResponse;
import com.tidemall.identity.api.AuthApi;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/merchant/v1/auth")
public class AuthController {

    private final AuthApi authApi;

    public AuthController(AuthApi authApi) {
        this.authApi = authApi;
    }

    @PostMapping("/nonce")
    public ApiResponse<AuthApi.NonceResponse> nonce(@Valid @RequestBody AuthApi.NonceRequest request) {
        return ApiResponse.ok(authApi.requestNonce(request.address(), request.chainId()));
    }

    @PostMapping("/verify")
    public ApiResponse<AuthApi.TokenResponse> verify(@Valid @RequestBody AuthApi.VerifyRequest request) {
        return ApiResponse.ok(authApi.verify(request));
    }

    @PostMapping("/refresh")
    public ApiResponse<AuthApi.TokenResponse> refresh(@Valid @RequestBody RefreshRequest request) {
        return ApiResponse.ok(authApi.refresh(request.refreshToken(), request.deviceId()));
    }

    @PostMapping("/logout")
    public ApiResponse<Void> logout(@Valid @RequestBody LogoutRequest request) {
        authApi.logout(request.refreshToken());
        return ApiResponse.ok(null);
    }

    public record RefreshRequest(@NotBlank String refreshToken, String deviceId) {
    }

    public record LogoutRequest(@NotBlank String refreshToken) {
    }
}
