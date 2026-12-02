package com.tidemall.app.admin.web;

import com.tidemall.common.security.RequireRole;
import com.tidemall.common.web.ApiResponse;
import com.tidemall.identity.api.AdminAccountApi;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/admin/v1/system/admins")
@RequireRole("PLATFORM_ADMIN")
public class SystemAdminController {

    private final AdminAccountApi adminAccountApi;

    public SystemAdminController(AdminAccountApi adminAccountApi) {
        this.adminAccountApi = adminAccountApi;
    }

    @GetMapping
    public ApiResponse<List<AdminAccountApi.AdminAccountView>> list() {
        return ApiResponse.ok(adminAccountApi.listAdmins());
    }

    @PostMapping
    public ApiResponse<AdminAccountApi.AdminAccountView> create(
            @Valid @RequestBody AdminAccountApi.CreateAdminCommand command) {
        return ApiResponse.ok(adminAccountApi.createAdmin(command));
    }

    @PostMapping("/{userId}:reset-password")
    public ApiResponse<Void> resetPassword(
            @PathVariable UUID userId,
            @Valid @RequestBody AdminAccountApi.ResetPasswordCommand command) {
        adminAccountApi.resetPassword(userId, command);
        return ApiResponse.ok(null);
    }

    @PostMapping("/{userId}:force-password-change")
    public ApiResponse<Void> forcePasswordChange(@PathVariable UUID userId) {
        adminAccountApi.forcePasswordChange(userId);
        return ApiResponse.ok(null);
    }
}
