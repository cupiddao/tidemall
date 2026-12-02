package com.tidemall.identity.api;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * 平台后台账号管理：列出/创建后台账号，重置密码或强制其下次登录修改密码。
 */
public interface AdminAccountApi {

    List<AdminAccountView> listAdmins();

    AdminAccountView createAdmin(CreateAdminCommand command);

    void resetPassword(UUID userId, ResetPasswordCommand command);

    void forcePasswordChange(UUID userId);

    record AdminAccountView(UUID userId,
                            String wallet,
                            String loginName,
                            String nickname,
                            List<String> roles,
                            String status,
                            boolean mustChangePassword,
                            Instant createdAt) {
    }

    record CreateAdminCommand(
            @NotBlank
            @Pattern(regexp = "^[A-Za-z0-9][A-Za-z0-9._@-]{3,63}$",
                    message = "账号需 4-64 位，以字母或数字开头，可含字母、数字、. _ @ -")
            String username,
            @NotBlank @Size(min = 8, max = 64, message = "密码长度需在 8-64 位之间")
            String password,
            @NotBlank
            @Pattern(regexp = "^(PLATFORM_ADMIN|PLATFORM_FINANCE|PLATFORM_SUPPORT)$",
                    message = "角色仅支持 PLATFORM_ADMIN / PLATFORM_FINANCE / PLATFORM_SUPPORT")
            String role) {
    }

    record ResetPasswordCommand(
            @NotBlank @Size(min = 8, max = 64, message = "密码长度需在 8-64 位之间")
            String password) {
    }
}
