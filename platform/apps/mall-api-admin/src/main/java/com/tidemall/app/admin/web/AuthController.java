package com.tidemall.app.admin.web;

import com.tidemall.common.security.CurrentUser;
import com.tidemall.common.web.ApiResponse;
import com.tidemall.identity.api.AdminMfaApi;
import com.tidemall.identity.api.AuthApi;
import com.tidemall.identity.api.PasswordAuthApi;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/admin/v1/auth")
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
    public ApiResponse<AdminLoginResponse> verify(@Valid @RequestBody AuthApi.VerifyRequest request) {
        return ApiResponse.ok(gate(authApi.verify(request)));
    }

    @PostMapping("/refresh")
    public ApiResponse<AuthApi.TokenResponse> refresh(@Valid @RequestBody RefreshRequest request) {
        return ApiResponse.ok(authApi.refresh(request.refreshToken(), request.deviceId()));
    }

    @PostMapping("/login")
    public ApiResponse<AdminLoginResponse> login(
            @Valid @RequestBody PasswordAuthApi.PasswordLoginRequest request) {
        return ApiResponse.ok(gate(passwordAuthApi.login(request)));
    }

    @PostMapping("/mfa/verify")
    public ApiResponse<AdminLoginResponse> verifyMfa(@Valid @RequestBody MfaVerifyRequest request) {
        return ApiResponse.ok(AdminLoginResponse.from(adminMfaApi.verifyChallenge(
                request.mfaToken(), request.code(), request.deviceId())));
    }

    /** 管理员开启 MFA 后，登录只返回短期 challenge，验证通过后才签发令牌。 */
    private AdminLoginResponse gate(AuthApi.TokenResponse session) {
        if (!adminMfaApi.isEnabled(session.user().id())) {
            return AdminLoginResponse.from(session);
        }
        authApi.logout(session.refreshToken());
        AdminMfaApi.Challenge challenge = adminMfaApi.startChallenge(session.user().id());
        return new AdminLoginResponse(null, null, 0, session.user(), false, true,
                challenge.mfaToken());
    }

    public record MfaVerifyRequest(@NotBlank String mfaToken, @NotBlank String code,
                                   String deviceId) {
    }

    public record AdminLoginResponse(String accessToken, String refreshToken, long expiresInSeconds,
                                    AuthApi.UserView user, boolean mustChangePassword,
                                    boolean mfaRequired, String mfaToken) {
        static AdminLoginResponse from(AuthApi.TokenResponse session) {
            return new AdminLoginResponse(session.accessToken(), session.refreshToken(),
                    session.expiresInSeconds(), session.user(), session.mustChangePassword(),
                    false, null);
        }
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

    public record RefreshRequest(@NotBlank String refreshToken, String deviceId) {
    }

    public record LogoutRequest(@NotBlank String refreshToken) {
    }
}
