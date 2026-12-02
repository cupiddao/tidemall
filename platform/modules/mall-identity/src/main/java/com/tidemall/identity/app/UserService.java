package com.tidemall.identity.app;

import com.tidemall.common.core.BizException;
import com.tidemall.identity.api.AuthApi;
import com.tidemall.identity.api.AuthErrorCode;
import com.tidemall.identity.api.Role;
import com.tidemall.identity.api.UserApi;
import com.tidemall.identity.domain.AppUser;
import com.tidemall.identity.domain.AppUserRepository;
import com.tidemall.identity.domain.CredentialRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.UUID;

@Service
public class UserService implements UserApi {

    private final AppUserRepository users;
    private final CredentialRepository credentials;

    public UserService(AppUserRepository users, CredentialRepository credentials) {
        this.users = users;
        this.credentials = credentials;
    }

    @Override
    public Optional<AuthApi.UserView> find(UUID userId) {
        return users.findById(userId).map(UserService::toView);
    }

    @Override
    public Optional<AuthApi.UserView> findByWallet(String wallet) {
        if (wallet == null || wallet.isBlank()) {
            return Optional.empty();
        }
        return users.findByPrimaryWallet(wallet.trim().toLowerCase(Locale.ROOT)).map(UserService::toView);
    }

    @Override
    public Optional<AuthApi.UserView> findByLoginName(String loginName) {
        if (loginName == null || loginName.isBlank()) {
            return Optional.empty();
        }
        return credentials.findByLoginName(loginName.trim().toLowerCase(Locale.ROOT))
                .flatMap(credential -> users.findById(credential.getUserId()))
                .map(UserService::toView);
    }

    @Override
    public AuthApi.UserView get(UUID userId) {
        return find(userId)
                .orElseThrow(() -> new BizException(AuthErrorCode.USER_NOT_FOUND, "user not found"));
    }

    @Override
    public boolean hasRole(UUID userId, Role role) {
        return users.findById(userId)
                .map(user -> user.hasRole(role.name()))
                .orElse(false);
    }

    @Override
    @Transactional
    public void grantRole(UUID userId, Role role) {
        AppUser user = users.findById(userId)
                .orElseThrow(() -> new BizException(AuthErrorCode.USER_NOT_FOUND, "user not found"));
        user.grantRole(role.name());
    }

    @Override
    @Transactional
    public void revokeRole(UUID userId, Role role) {
        AppUser user = users.findById(userId)
                .orElseThrow(() -> new BizException(AuthErrorCode.USER_NOT_FOUND, "user not found"));
        user.revokeRole(role.name());
    }

    private static AuthApi.UserView toView(AppUser user) {
        return new AuthApi.UserView(user.getId(), user.getPrimaryWallet(), user.getNickname(),
                user.getAvatarUrl(), List.copyOf(user.getRoles()));
    }
}
