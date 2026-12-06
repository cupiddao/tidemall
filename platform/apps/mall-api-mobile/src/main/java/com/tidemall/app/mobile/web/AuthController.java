package com.tidemall.app.mobile.web;

import com.tidemall.common.core.BizException;
import com.tidemall.common.security.CurrentUser;
import com.tidemall.common.web.ApiResponse;
import com.tidemall.identity.api.AdminMfaApi;
import com.tidemall.identity.api.AuthApi;
import com.tidemall.identity.api.AuthErrorCode;
import com.tidemall.identity.api.PasswordAuthApi;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/app/v1/auth")
public class AuthController {

    private final AuthApi authApi;
    private final PasswordAuthApi passwordAuthApi;
    private final AdminMfaApi adminMfaApi;

    public AuthController(AuthApi authApi, PasswordAuthApi passwordAuthApi, AdminMfaApi adminMfaApi) {
        this.authApi = authApi;
        this.passwordAuthApi = passwordAuthApi;
        this.adminMfaApi = adminMfaApi;
    }

    @PostMapping("/nonce")
    public ApiResponse<AuthApi.NonceResponse> nonce(@Valid @RequestBody AuthApi.NonceRequest request) {
        return ApiResponse.ok(authApi.requestNonce(request.address(), request.chainId()));
    }

    @PostMapping("/verify")
    public ApiResponse<AuthApi.TokenResponse> verify(@Valid @RequestBody AuthApi.VerifyRequest request) {
        return ApiResponse.ok(denyAdminMfaBypass(authApi.verify(request)));
    }

    @PostMapping("/refresh")
    public ApiResponse<AuthApi.TokenResponse> refresh(@Valid @RequestBody RefreshRequest request) {
        return ApiResponse.ok(authApi.refresh(request.refreshToken(), request.deviceId()));
    }

    @PostMapping("/register")
    public ApiResponse<AuthApi.TokenResponse> register(
            @Valid @RequestBody PasswordAuthApi.RegisterRequest request) {
        return ApiResponse.ok(passwordAuthApi.register(request));
    }

    @PostMapping("/login")
    public ApiResponse<AuthApi.TokenResponse> login(
            @Valid @RequestBody PasswordAuthApi.PasswordLoginRequest request) {
        return ApiResponse.ok(denyAdminMfaBypass(passwordAuthApi.login(request)));
    }

    @PutMapping("/password")
    public ApiResponse<Void> changePassword(
            @Valid @RequestBody PasswordAuthApi.ChangePasswordCommand command) {
        passwordAuthApi.changePassword(CurrentUser.requireId(), command);
        return ApiResponse.ok(null);
    }

    @PostMapping("/logout")
    public ApiResponse<Void> logout(@Valid @RequestBody LogoutRequest request) {
        authApi.logout(request.refreshToken());
        return ApiResponse.ok(null);
    }

    /** 平台管理员开启 MFA 后，不允许从移动端绕过两步验证签发令牌。 */
    private AuthApi.TokenResponse denyAdminMfaBypass(AuthApi.TokenResponse session) {
        if (adminMfaApi.isEnabled(session.user().id())) {
            authApi.logout(session.refreshToken());
            throw new BizException(AuthErrorCode.MFA_REQUIRED,
                    "管理员账号需在平台后台完成两步验证");
        }
        return session;
    }

    public record RefreshRequest(@NotBlank String refreshToken, String deviceId) {
    }

    public record LogoutRequest(@NotBlank String refreshToken) {
    }
}
