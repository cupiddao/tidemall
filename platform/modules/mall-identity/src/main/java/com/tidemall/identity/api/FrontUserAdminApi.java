package com.tidemall.identity.api;

import com.tidemall.common.core.PageResult;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * 前端（移动端）账号管理：分页查询、启停用、重置密码与强制改密。
 * 后台账号（PLATFORM_* 角色）由 {@link AdminAccountApi} 管理，这里只展示非后台账号。
 */
public interface FrontUserAdminApi {

    PageResult<FrontUserView> search(String keyword, String status, int page, int size);

    FrontUserView updateStatus(UUID userId, String status);

    void resetPassword(UUID userId, String password);

    void forcePasswordChange(UUID userId);

    record FrontUserView(UUID userId,
                         Long userNo,
                         String wallet,
                         String loginName,
                         String nickname,
                         List<String> roles,
                         String status,
                         String inviteCode,
                         boolean mustChangePassword,
                         Instant createdAt) {
    }
}
