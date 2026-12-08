package com.tidemall.identity.app;

import com.tidemall.common.core.BizException;
import com.tidemall.identity.api.AuthApi;
import com.tidemall.identity.api.AuthErrorCode;
import com.tidemall.identity.api.Role;
import com.tidemall.identity.api.UserApi;
import com.tidemall.identity.domain.AppUser;
import com.tidemall.identity.domain.AppUserRepository;
import com.tidemall.identity.domain.Credential;
import com.tidemall.identity.domain.CredentialRepository;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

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
    public Optional<AuthApi.UserView> findByUserNo(long userNo) {
        return users.findByUserNo(userNo).map(UserService::toView);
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
    public Map<UUID, AuthApi.UserView> findByIds(Collection<UUID> userIds) {
        if (userIds == null || userIds.isEmpty()) {
            return Map.of();
        }
        return users.findByIds(userIds).stream()
                .collect(Collectors.toMap(AppUser::getId, UserService::toView));
    }

    @Override
    public Map<UUID, String> findLoginNames(Collection<UUID> userIds) {
        if (userIds == null || userIds.isEmpty()) {
            return Map.of();
        }
        return credentials.findByIds(userIds).stream()
                .collect(Collectors.toMap(Credential::getUserId, Credential::getLoginName));
    }

    @Override
    public List<AuthApi.UserView> search(String keyword, int limit) {
        if (keyword == null || keyword.isBlank()) {
            return List.of();
        }
        String pattern = "%" + keyword.trim().toLowerCase(Locale.ROOT) + "%";
        int capped = Math.max(1, Math.min(limit, 100));
        PageRequest pageable = PageRequest.of(0, capped);
        LinkedHashSet<UUID> ids = new LinkedHashSet<>();
        users.search(pattern, pageable).forEach(user -> ids.add(user.getId()));
        credentials.searchLoginNames(pattern, pageable).forEach(credential -> ids.add(credential.getUserId()));
        return users.findByIds(ids).stream().map(UserService::toView).toList();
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
        return new AuthApi.UserView(user.getId(), user.getUserNo(), user.getPrimaryWallet(), user.getNickname(),
                user.getAvatarUrl(), List.copyOf(user.getRoles()));
    }
}
