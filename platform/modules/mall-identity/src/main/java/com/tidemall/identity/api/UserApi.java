package com.tidemall.identity.api;

import java.util.Optional;
import java.util.UUID;

public interface UserApi {

    Optional<AuthApi.UserView> find(UUID userId);

    Optional<AuthApi.UserView> findByWallet(String wallet);

    Optional<AuthApi.UserView> findByLoginName(String loginName);

    AuthApi.UserView get(UUID userId);

    boolean hasRole(UUID userId, Role role);

    void grantRole(UUID userId, Role role);

    void revokeRole(UUID userId, Role role);
}
