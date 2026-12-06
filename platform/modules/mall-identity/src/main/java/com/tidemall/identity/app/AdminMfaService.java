package com.tidemall.identity.app;

import com.tidemall.common.core.BizException;
import com.tidemall.identity.api.AdminMfaApi;
import com.tidemall.identity.api.AuthApi;
import com.tidemall.identity.api.AuthErrorCode;
import com.tidemall.identity.domain.AdminMfa;
import com.tidemall.identity.domain.AdminMfaRepository;
import com.tidemall.identity.domain.AppUser;
import com.tidemall.identity.domain.AppUserRepository;
import com.tidemall.identity.domain.RefreshTokenRepository;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.security.SecureRandom;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

@Service
public class AdminMfaService implements AdminMfaApi {

    private static final String CHALLENGE_PREFIX = "auth:mfa:challenge:";
    private static final String ATTEMPTS_PREFIX = "auth:mfa:attempts:";
    private static final Duration CHALLENGE_TTL = Duration.ofMinutes(5);
    private static final int MAX_ATTEMPTS = 5;
    private static final SecureRandom RANDOM = new SecureRandom();
    private static final int RECOVERY_CODE_COUNT = 8;

    private final AdminMfaRepository repository;
    private final AppUserRepository users;
    private final TokenIssuer tokenIssuer;
    private final StringRedisTemplate redis;
    private final TotpService totp;
    private final RefreshTokenRepository refreshTokens;

    public AdminMfaService(AdminMfaRepository repository, AppUserRepository users,
                           TokenIssuer tokenIssuer, StringRedisTemplate redis, TotpService totp,
                           RefreshTokenRepository refreshTokens) {
        this.repository = repository;
        this.users = users;
        this.tokenIssuer = tokenIssuer;
        this.redis = redis;
        this.totp = totp;
        this.refreshTokens = refreshTokens;
    }

    @Override
    @Transactional(readOnly = true)
    public StatusView status(UUID userId) {
        return new StatusView(isEnabled(userId));
    }

    @Override
    @Transactional(readOnly = true)
    public boolean isEnabled(UUID userId) {
        return repository.findById(userId).map(AdminMfa::isEnabled).orElse(false);
    }

    @Override
    @Transactional
    public SetupView setup(UUID userId) {
        AdminMfa existing = repository.findById(userId).orElse(null);
        if (existing != null && existing.isEnabled()) {
            throw new BizException(AuthErrorCode.MFA_ALREADY_ENABLED, "MFA 已开启");
        }
        String secret = totp.generateSecret();
        List<String> recoveryCodes = totp.generateRecoveryCodes(RECOVERY_CODE_COUNT);
        String hashes = recoveryCodes.stream()
                .map(code -> TotpService.sha256(normalizeRecoveryCode(code)))
                .reduce((a, b) -> a + "\n" + b)
                .orElse("");
        repository.save(AdminMfa.pending(userId, secret, hashes));
        AppUser user = users.findById(userId)
                .orElseThrow(() -> new BizException(AuthErrorCode.USER_NOT_FOUND, "user not found"));
        String account = user.getId().toString();
        return new SetupView(secret, totp.otpauthUrl("TideMall 平台后台", account, secret), recoveryCodes);
    }

    @Override
    @Transactional
    public void confirm(UUID userId, String code) {
        AdminMfa mfa = repository.findById(userId)
                .orElseThrow(() -> new BizException(AuthErrorCode.MFA_NOT_SETUP, "请先开始 MFA 设置"));
        if (mfa.isEnabled()) {
            throw new BizException(AuthErrorCode.MFA_ALREADY_ENABLED, "MFA 已开启");
        }
        long step = totp.verify(mfa.getSecret(), code);
        if (step < 0) {
            throw new BizException(AuthErrorCode.MFA_CODE_INVALID, "动态验证码错误");
        }
        mfa.enable(mfa.getSecret(), mfa.getRecoveryCodes(), step);
        repository.save(mfa);
        // 先落库再执行 refresh_token 批量更新，避免 clearAutomatically 丢弃脏实体
        repository.flush();
        refreshTokens.revokeAllForUser(userId, Instant.now());
    }

    @Override
    @Transactional
    public void disable(UUID userId, String code) {
        AdminMfa mfa = repository.findById(userId)
                .filter(AdminMfa::isEnabled)
                .orElseThrow(() -> new BizException(AuthErrorCode.MFA_NOT_ENABLED, "MFA 未开启"));
        if (!verifyCode(mfa, code)) {
            throw new BizException(AuthErrorCode.MFA_CODE_INVALID, "动态验证码或恢复码错误");
        }
        repository.delete(mfa);
    }

    @Override
    public Challenge startChallenge(UUID userId) {
        byte[] bytes = new byte[32];
        RANDOM.nextBytes(bytes);
        String token = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
        redis.opsForValue().set(CHALLENGE_PREFIX + token, userId.toString(), CHALLENGE_TTL);
        redis.delete(ATTEMPTS_PREFIX + token);
        return new Challenge(token);
    }

    @Override
    public AuthApi.TokenResponse verifyChallenge(String mfaToken, String code, String deviceId) {
        if (mfaToken == null || mfaToken.isBlank()) {
            throw new BizException(AuthErrorCode.MFA_CHALLENGE_INVALID, "登录验证已过期，请重新登录");
        }
        String userId = redis.opsForValue().get(CHALLENGE_PREFIX + mfaToken);
        if (userId == null) {
            throw new BizException(AuthErrorCode.MFA_CHALLENGE_INVALID, "登录验证已过期，请重新登录");
        }
        AdminMfa mfa = repository.findById(UUID.fromString(userId))
                .filter(AdminMfa::isEnabled)
                .orElseThrow(() -> new BizException(AuthErrorCode.MFA_CHALLENGE_INVALID,
                        "登录验证已过期，请重新登录"));
        if (!verifyCode(mfa, code)) {
            Long attempts = redis.opsForValue().increment(ATTEMPTS_PREFIX + mfaToken);
            if (attempts != null && attempts == 1) {
                redis.expire(ATTEMPTS_PREFIX + mfaToken, CHALLENGE_TTL);
            }
            if (attempts != null && attempts >= MAX_ATTEMPTS) {
                redis.delete(CHALLENGE_PREFIX + mfaToken);
                throw new BizException(AuthErrorCode.MFA_LOCKED, "验证失败次数过多，请重新登录");
            }
            throw new BizException(AuthErrorCode.MFA_CODE_INVALID, "动态验证码错误");
        }
        redis.delete(CHALLENGE_PREFIX + mfaToken);
        redis.delete(ATTEMPTS_PREFIX + mfaToken);
        AppUser user = users.findById(UUID.fromString(userId))
                .orElseThrow(() -> new BizException(AuthErrorCode.USER_NOT_FOUND, "user not found"));
        if (!"ACTIVE".equals(user.getStatus())) {
            throw new BizException(AuthErrorCode.ACCOUNT_DISABLED, "账号已被停用，请联系平台客服");
        }
        return tokenIssuer.issue(user, deviceId);
    }

    private boolean verifyCode(AdminMfa mfa, String code) {
        String normalized = normalizeRecoveryCode(code);
        String[] hashes = mfa.getRecoveryCodes().isEmpty()
                ? new String[0] : mfa.getRecoveryCodes().split("\n");
        String hash = TotpService.sha256(normalized);
        for (int i = 0; i < hashes.length; i++) {
            if (hashes[i].equals(hash)) {
                List<String> remaining = new ArrayList<>(List.of(hashes));
                remaining.remove(i);
                mfa.consumeRecoveryCode(String.join("\n", remaining));
                repository.save(mfa);
                return true;
            }
        }
        long step = totp.verify(mfa.getSecret(), code);
        if (step < 0) {
            return false;
        }
        Long last = mfa.getLastUsedStep();
        if (last != null && step <= last) {
            return false;
        }
        mfa.markUsed(step);
        repository.save(mfa);
        return true;
    }

    private static String normalizeRecoveryCode(String code) {
        return code == null ? "" : code.replaceAll("[^A-Za-z0-9]", "").toUpperCase(Locale.ROOT);
    }
}
