package com.tidemall.identity.app;

import com.tidemall.common.core.BizException;
import com.tidemall.common.core.CommonErrorCode;
import com.tidemall.common.core.PageResult;
import com.tidemall.identity.api.AuthErrorCode;
import com.tidemall.identity.api.FrontUserAdminApi;
import com.tidemall.identity.domain.AppUser;
import com.tidemall.identity.domain.AppUserRepository;
import com.tidemall.identity.domain.Credential;
import com.tidemall.identity.domain.CredentialRepository;
import com.tidemall.identity.domain.FrontUserSearchRepository;
import com.tidemall.identity.domain.RefreshTokenRepository;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;

@Service
public class FrontUserAdminService implements FrontUserAdminApi {

    private final FrontUserSearchRepository searchRepository;
    private final AppUserRepository users;
    private final CredentialRepository credentials;
    private final PasswordHasher hasher;
    private final RefreshTokenRepository refreshTokens;

    public FrontUserAdminService(FrontUserSearchRepository searchRepository, AppUserRepository users,
                                 CredentialRepository credentials, PasswordHasher hasher,
                                 RefreshTokenRepository refreshTokens) {
        this.searchRepository = searchRepository;
        this.users = users;
        this.credentials = credentials;
        this.hasher = hasher;
        this.refreshTokens = refreshTokens;
    }

    @Override
    @Transactional(readOnly = true)
    public PageResult<FrontUserView> search(String keyword, String status, int page, int size) {
        int safePage = Math.max(page, 1);
        int safeSize = Math.min(Math.max(size, 1), 100);
        Page<AppUser> found = searchRepository.search(keyword, status,
                PageRequest.of(safePage - 1, safeSize));
        List<UUID> ids = found.getContent().stream().map(AppUser::getId).toList();
        Map<UUID, Credential> credentialByUser = credentials.findByIds(ids).stream()
                .collect(Collectors.toMap(Credential::getUserId, credential -> credential));
        List<FrontUserView> items = found.getContent().stream()
                .map(user -> toView(user, credentialByUser.get(user.getId())))
                .toList();
        return new PageResult<>(items, safePage, safeSize, found.getTotalElements());
    }

    @Override
    @Transactional
    public FrontUserView updateStatus(UUID userId, String status) {
        if (!"ACTIVE".equals(status) && !"FROZEN".equals(status)) {
            throw new BizException(CommonErrorCode.VALIDATION_FAILED, "状态仅支持 ACTIVE / FROZEN");
        }
        AppUser user = users.findById(userId)
                .orElseThrow(() -> new BizException(AuthErrorCode.USER_NOT_FOUND, "用户不存在"));
        user.changeStatus(status);
        users.save(user);
        users.flush();
        if ("FROZEN".equals(status)) {
            refreshTokens.revokeAllForUser(userId, Instant.now());
        }
        Credential credential = credentials.findById(userId).orElse(null);
        return toView(user, credential);
    }

    @Override
    @Transactional
    public void resetPassword(UUID userId, String password) {
        Credential credential = credentials.findByIdForUpdate(userId)
                .orElseThrow(() -> new BizException(AuthErrorCode.USER_NOT_FOUND, "该用户没有登录密码"));
        credential.resetPassword(hasher.hash(password));
        credentials.save(credential);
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

    private static FrontUserView toView(AppUser user, Credential credential) {
        List<String> roles = user.getRoles().stream().sorted().toList();
        return new FrontUserView(user.getId(), user.getUserNo(), user.getPrimaryWallet(),
                credential == null ? null : credential.getLoginName(),
                user.getNickname(), roles, user.getStatus(), user.getInviteCode(),
                credential != null && credential.isMustChangePassword(), user.getCreatedAt());
    }
}
