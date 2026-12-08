package com.tidemall.identity.app;

import com.tidemall.common.core.BizException;
import com.tidemall.identity.api.AuthApi;
import com.tidemall.identity.api.AuthErrorCode;
import com.tidemall.identity.api.PasswordAuthApi;
import com.tidemall.identity.domain.AppUser;
import com.tidemall.identity.domain.AppUserRepository;
import com.tidemall.identity.domain.Credential;
import com.tidemall.identity.domain.CredentialRepository;
import com.tidemall.identity.domain.RefreshTokenRepository;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.Locale;
import java.util.UUID;

@Service
public class PasswordAuthService implements PasswordAuthApi {

    private final AppUserRepository users;
    private final CredentialRepository credentials;
    private final PasswordHasher hasher;
    private final TokenIssuer tokenIssuer;
    private final ReferralService referralService;
    private final RefreshTokenRepository refreshTokens;
    private final UserNoAllocator userNoAllocator;

    public PasswordAuthService(AppUserRepository users, CredentialRepository credentials,
                               PasswordHasher hasher, TokenIssuer tokenIssuer,
                               ReferralService referralService,
                               RefreshTokenRepository refreshTokens, UserNoAllocator userNoAllocator) {
        this.users = users;
        this.credentials = credentials;
        this.hasher = hasher;
        this.userNoAllocator = userNoAllocator;
        this.tokenIssuer = tokenIssuer;
        this.referralService = referralService;
        this.refreshTokens = refreshTokens;
    }

    @Override
    @Transactional
    public AuthApi.TokenResponse register(RegisterRequest request) {
        String loginName = normalize(request.username());
        if (request.inviteCode() == null || request.inviteCode().isBlank()) {
            throw new BizException(AuthErrorCode.INVITE_CODE_INVALID, "注册必须填写邀请码");
        }
        String nickname = request.nickname() == null || request.nickname().isBlank()
                ? loginName
                : request.nickname().trim();
        if (credentials.existsByLoginName(loginName)) {
            throw new BizException(AuthErrorCode.LOGIN_NAME_TAKEN, "该账号已被注册");
        }
        try {
            AppUser user = AppUser.passwordUser(nickname);
            user.assignUserNo(userNoAllocator.next());
            referralService.attachOnCreate(user, request.inviteCode());
            user = users.save(user);
            Credential credential = credentials.save(Credential.register(
                    user.getId(), loginName, hasher.hash(request.password())));
            return tokenIssuer.issue(user, request.deviceId());
        } catch (DataIntegrityViolationException ex) {
            // 并发注册同一账号时由唯一索引兜底
            throw new BizException(AuthErrorCode.LOGIN_NAME_TAKEN, "该账号已被注册");
        }
    }

    @Override
    @Transactional(noRollbackFor = BizException.class)
    public AuthApi.TokenResponse login(PasswordLoginRequest request) {
        String loginName = normalize(request.username());
        Instant now = Instant.now();
        Credential found = credentials.findByLoginName(loginName).orElse(null);
        if (found == null) {
            hasher.burnTime(request.password());
            throw new BizException(AuthErrorCode.INVALID_CREDENTIALS, "账号或密码错误");
        }
        // 失败计数必须串行化，避免并发登录请求互相覆盖计数绕过锁定
        Credential credential = credentials.findByIdForUpdate(found.getUserId()).orElse(found);
        if (credential.isLocked(now)) {
            throw new BizException(AuthErrorCode.ACCOUNT_LOCKED, "登录失败次数过多，请 15 分钟后再试");
        }
        if (!hasher.matches(request.password(), credential.getPasswordHash())) {
            credential.recordFailure(now);
            credentials.save(credential);
            throw new BizException(AuthErrorCode.INVALID_CREDENTIALS, "账号或密码错误");
        }
        credential.recordSuccess(now);
        credentials.save(credential);
        AppUser user = users.findById(credential.getUserId())
                .orElseThrow(() -> new BizException(AuthErrorCode.INVALID_CREDENTIALS, "账号或密码错误"));
        if (!"ACTIVE".equals(user.getStatus())) {
            throw new BizException(AuthErrorCode.ACCOUNT_DISABLED, "账号已被停用，请联系平台客服");
        }
        return tokenIssuer.issue(user, request.deviceId());
    }

    @Override
    @Transactional(noRollbackFor = BizException.class)
    public void changePassword(UUID userId, ChangePasswordCommand command) {
        if (userId == null) {
            throw new BizException(AuthErrorCode.USER_NOT_FOUND, "user not found");
        }
        Instant now = Instant.now();
        Credential credential = credentials.findByIdForUpdate(userId)
                .orElseThrow(() -> new BizException(AuthErrorCode.USER_NOT_FOUND, "该账号未设置登录密码"));
        if (credential.isLocked(now)) {
            throw new BizException(AuthErrorCode.ACCOUNT_LOCKED, "登录失败次数过多，请 15 分钟后再试");
        }
        if (!hasher.matches(command.oldPassword(), credential.getPasswordHash())) {
            credential.recordFailure(now);
            credentials.save(credential);
            throw new BizException(AuthErrorCode.INVALID_CREDENTIALS, "原密码错误");
        }
        credential.changePassword(hasher.hash(command.newPassword()));
        credentials.save(credential);
        credentials.flush();
        refreshTokens.revokeAllForUser(userId, now);
    }

    private static String normalize(String username) {
        if (username == null || username.isBlank()) {
            throw new BizException(AuthErrorCode.INVALID_CREDENTIALS, "账号或密码错误");
        }
        return username.trim().toLowerCase(Locale.ROOT);
    }
}
