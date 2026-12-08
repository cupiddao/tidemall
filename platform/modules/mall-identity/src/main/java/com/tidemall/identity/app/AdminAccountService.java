package com.tidemall.identity.app;

import com.tidemall.common.core.BizException;
import com.tidemall.identity.api.AdminAccountApi;
import com.tidemall.identity.api.AuthErrorCode;
import com.tidemall.identity.domain.AppUser;
import com.tidemall.identity.domain.AppUserRepository;
import com.tidemall.identity.domain.Credential;
import com.tidemall.identity.domain.CredentialRepository;
import com.tidemall.identity.domain.RefreshTokenRepository;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.Instant;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

@Service
public class AdminAccountService implements AdminAccountApi {

    private static final List<String> ADMIN_ROLES =
            List.of("PLATFORM_ADMIN", "PLATFORM_FINANCE", "PLATFORM_SUPPORT");

    private final AppUserRepository users;
    private final CredentialRepository credentials;
    private final PasswordHasher hasher;
    private final RefreshTokenRepository refreshTokens;
    private final UserNoAllocator userNoAllocator;

    public AdminAccountService(AppUserRepository users, CredentialRepository credentials,
                               PasswordHasher hasher, RefreshTokenRepository refreshTokens, UserNoAllocator userNoAllocator) {
        this.users = users;
        this.credentials = credentials;
        this.hasher = hasher;
        this.userNoAllocator = userNoAllocator;
        this.refreshTokens = refreshTokens;
    }

    @Override
    @Transactional(readOnly = true)
    public List<AdminAccountView> listAdmins() {
        List<AppUser> admins = users.findByRoleIn(ADMIN_ROLES);
        Map<UUID, Credential> credentialByUser = credentials
                .findByIds(admins.stream().map(AppUser::getId).toList())
                .stream()
                .collect(java.util.stream.Collectors.toMap(Credential::getUserId, credential -> credential));
        return admins.stream()
                .map(user -> toView(user, credentialByUser.get(user.getId())))
                .toList();
    }

    @Override
    @Transactional
    public AdminAccountView createAdmin(CreateAdminCommand command) {
        String loginName = command.username().trim().toLowerCase(Locale.ROOT);
        if (credentials.existsByLoginName(loginName)) {
            throw new BizException(AuthErrorCode.LOGIN_NAME_TAKEN, "该账号已被注册");
        }
        try {
            AppUser user = AppUser.passwordUser(loginName);
            user.assignUserNo(userNoAllocator.next());
            user.grantRole(command.role());
            user = users.save(user);
            Credential credential = Credential.register(user.getId(), loginName,
                    hasher.hash(command.password()));
            credential.requirePasswordChange();
            credentials.save(credential);
            return toView(user, credential);
        } catch (DataIntegrityViolationException ex) {
            throw new BizException(AuthErrorCode.LOGIN_NAME_TAKEN, "该账号已被注册");
        }
    }

    @Override
    @Transactional
    public void resetPassword(UUID userId, ResetPasswordCommand command) {
        Credential credential = credentials.findByIdForUpdate(userId)
                .orElseThrow(() -> new BizException(AuthErrorCode.USER_NOT_FOUND, "该用户没有登录密码"));
        credential.resetPassword(hasher.hash(command.password()));
        credentials.save(credential);
        // 先 flush 再执行 refresh_token 批量更新，避免 clearAutomatically 丢弃密码变更
        credentials.flush();
        refreshTokens.revokeAllForUser(userId, Instant.now());
    }

    @Override
    @Transactional
    public void forcePasswordChange(UUID userId) {
        Credential credential = credentials.findByIdForUpdate(userId)
                .orElseThrow(() -> new BizException(AuthErrorCode.USER_NOT_FOUND, "该用户没有登录密码"));
        credential.requirePasswordChange();
        credentials.save(credential);
        credentials.flush();
        refreshTokens.revokeAllForUser(userId, Instant.now());
    }

    private static AdminAccountView toView(AppUser user, Credential credential) {
        List<String> roles = user.getRoles().stream().sorted(Comparator.naturalOrder()).toList();
        return new AdminAccountView(user.getId(), user.getPrimaryWallet(),
                credential == null ? null : credential.getLoginName(),
                user.getNickname(), roles, user.getStatus(),
                credential != null && credential.isMustChangePassword(),
                user.getCreatedAt());
    }
}
