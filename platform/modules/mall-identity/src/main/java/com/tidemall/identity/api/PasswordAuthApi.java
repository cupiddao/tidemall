package com.tidemall.identity.api;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.util.UUID;

/**
 * 账号密码注册与登录。与钱包签名登录（{@link AuthApi}）并列，签发同样的令牌。
 */
public interface PasswordAuthApi {

    AuthApi.TokenResponse register(RegisterRequest request);

    AuthApi.TokenResponse login(PasswordLoginRequest request);

    void changePassword(UUID userId, ChangePasswordCommand command);

    record RegisterRequest(
            @NotBlank
            @Pattern(regexp = "^[A-Za-z0-9][A-Za-z0-9._@-]{3,63}$",
                    message = "账号需 4-64 位，以字母或数字开头，可含字母、数字、. _ @ -")
            String username,
            @NotBlank @Size(min = 8, max = 64, message = "密码长度需在 8-64 位之间")
            String password,
            @Size(max = 40) String nickname,
            @NotBlank
            @Pattern(regexp = "^[A-Za-z0-9]{4,16}$", message = "邀请码需为 4-16 位字母或数字")
            String inviteCode,
            String deviceId) {
    }

    record ChangePasswordCommand(@NotBlank String oldPassword,
                                 @NotBlank @Size(min = 8, max = 64, message = "密码长度需在 8-64 位之间")
                                 String newPassword) {
    }

    record PasswordLoginRequest(@NotBlank String username,
                                @NotBlank String password,
                                String deviceId) {
    }
}
