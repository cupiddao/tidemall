package com.tidemall.app.admin.web;

import com.tidemall.common.core.PageResult;
import com.tidemall.common.security.RequireRole;
import com.tidemall.common.web.ApiResponse;
import com.tidemall.identity.api.AdminAccountApi;
import com.tidemall.identity.api.FrontUserAdminApi;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

@RestController
@RequestMapping("/api/admin/v1/system/users")
@RequireRole("PLATFORM_ADMIN")
public class SystemUserController {

    private final FrontUserAdminApi frontUserAdminApi;

    public SystemUserController(FrontUserAdminApi frontUserAdminApi) {
        this.frontUserAdminApi = frontUserAdminApi;
    }

    @GetMapping
    public ApiResponse<PageResult<FrontUserAdminApi.FrontUserView>> search(
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false) String status,
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "20") int size) {
        return ApiResponse.ok(frontUserAdminApi.search(keyword, status, page, size));
    }

    @PostMapping("/{userId}:status")
    public ApiResponse<FrontUserAdminApi.FrontUserView> updateStatus(
            @PathVariable UUID userId,
            @Valid @RequestBody UpdateStatusRequest request) {
        return ApiResponse.ok(frontUserAdminApi.updateStatus(userId, request.status()));
    }

    @PostMapping("/{userId}:reset-password")
    public ApiResponse<Void> resetPassword(
            @PathVariable UUID userId,
            @Valid @RequestBody AdminAccountApi.ResetPasswordCommand command) {
        frontUserAdminApi.resetPassword(userId, command.password());
        return ApiResponse.ok(null);
    }

    @PostMapping("/{userId}:force-password-change")
    public ApiResponse<Void> forcePasswordChange(@PathVariable UUID userId) {
        frontUserAdminApi.forcePasswordChange(userId);
        return ApiResponse.ok(null);
    }

    public record UpdateStatusRequest(
            @NotBlank
            @Pattern(regexp = "^(ACTIVE|FROZEN)$", message = "状态仅支持 ACTIVE / FROZEN")
            String status) {
    }
}
