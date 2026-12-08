package com.tidemall.identity.api;

import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

public interface UserApi {

    Optional<AuthApi.UserView> find(UUID userId);

    Optional<AuthApi.UserView> findByWallet(String wallet);

    Optional<AuthApi.UserView> findByUserNo(long userNo);

    Optional<AuthApi.UserView> findByLoginName(String loginName);

    /** 批量取用户视图，用于后台列表展示（避免逐行查询）。 */
    Map<UUID, AuthApi.UserView> findByIds(Collection<UUID> userIds);

    /** 批量取账号密码登录名（钱包用户没有记录）。 */
    Map<UUID, String> findLoginNames(Collection<UUID> userIds);

    /** 按钱包地址 / 昵称 / 登录名模糊搜索，最多返回 limit 个。 */
    List<AuthApi.UserView> search(String keyword, int limit);

    AuthApi.UserView get(UUID userId);

    boolean hasRole(UUID userId, Role role);

    void grantRole(UUID userId, Role role);

    void revokeRole(UUID userId, Role role);
}
