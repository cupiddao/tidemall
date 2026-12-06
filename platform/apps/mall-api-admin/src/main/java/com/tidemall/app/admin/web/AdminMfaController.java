package com.tidemall.app.admin.web;

import com.tidemall.common.security.CurrentUser;
import com.tidemall.common.security.RequireRole;
import com.tidemall.common.web.ApiResponse;
import com.tidemall.identity.api.AdminMfaApi;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** 当前平台管理员的 MFA 设置。 */
@RestController
@RequestMapping("/api/admin/v1/auth/mfa")
@RequireRole({"PLATFORM_ADMIN", "PLATFORM_FINANCE", "PLATFORM_SUPPORT"})
public class AdminMfaController {

    private final AdminMfaApi mfaApi;

    public AdminMfaController(AdminMfaApi mfaApi) {
        this.mfaApi = mfaApi;
    }

    @GetMapping("/status")
    public ApiResponse<AdminMfaApi.StatusView> status() {
        return ApiResponse.ok(mfaApi.status(CurrentUser.requireId()));
    }

    @PostMapping("/setup")
    public ApiResponse<AdminMfaApi.SetupView> setup() {
        return ApiResponse.ok(mfaApi.setup(CurrentUser.requireId()));
    }

    @PostMapping("/confirm")
    public ApiResponse<Void> confirm(@Valid @RequestBody CodeRequest request) {
        mfaApi.confirm(CurrentUser.requireId(), request.code());
        return ApiResponse.ok(null);
    }

    @PostMapping("/disable")
    public ApiResponse<Void> disable(@Valid @RequestBody CodeRequest request) {
        mfaApi.disable(CurrentUser.requireId(), request.code());
        return ApiResponse.ok(null);
    }

    public record CodeRequest(@NotBlank String code) {
    }
}
