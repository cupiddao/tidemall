package com.tidemall.identity.app;

import com.tidemall.common.security.JwtProperties;
import com.tidemall.common.security.JwtService;
import com.tidemall.identity.api.AuthApi;
import com.tidemall.identity.domain.AppUser;
import com.tidemall.identity.domain.CredentialRepository;
import com.tidemall.identity.domain.RefreshToken;
import com.tidemall.identity.domain.RefreshTokenRepository;
import org.springframework.stereotype.Component;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.util.Base64;
import java.util.List;

/**
 * 签发 access/refresh 令牌并把用户转成对外视图。钱包登录与账号密码登录共用，
 * 保证两条登录路径的令牌、刷新与失效语义完全一致。
 */
@Component
public class TokenIssuer {

    private static final SecureRandom RANDOM = new SecureRandom();

    private final JwtService jwtService;
    private final JwtProperties jwtProperties;
    private final RefreshTokenRepository refreshTokens;
    private final CredentialRepository credentials;

    public TokenIssuer(JwtService jwtService, JwtProperties jwtProperties,
                       RefreshTokenRepository refreshTokens, CredentialRepository credentials) {
        this.jwtService = jwtService;
        this.jwtProperties = jwtProperties;
        this.refreshTokens = refreshTokens;
        this.credentials = credentials;
    }

    public AuthApi.TokenResponse issue(AppUser user, String deviceId) {
        String accessToken = jwtService.issueAccessToken(
                user.getId().toString(), user.getPrimaryWallet(), List.copyOf(user.getRoles()), null);
        String rawRefreshToken = Base64.getUrlEncoder().withoutPadding().encodeToString(randomBytes(32));
        refreshTokens.save(RefreshToken.issue(
                user.getId(), sha256(rawRefreshToken), deviceId, jwtProperties.getRefreshTtl()));
        boolean mustChangePassword = credentials.findById(user.getId())
                .map(credential -> credential.isMustChangePassword())
                .orElse(false);
        return new AuthApi.TokenResponse(accessToken, rawRefreshToken, jwtService.accessTtlSeconds(),
                toView(user), mustChangePassword);
    }

    private static AuthApi.UserView toView(AppUser user) {
        return new AuthApi.UserView(user.getId(), user.getUserNo(), user.getPrimaryWallet(), user.getNickname(),
                user.getAvatarUrl(), List.copyOf(user.getRoles()));
    }

    private static byte[] randomBytes(int size) {
        byte[] bytes = new byte[size];
        RANDOM.nextBytes(bytes);
        return bytes;
    }

    private static byte[] sha256(String value) {
        try {
            return MessageDigest.getInstance("SHA-256").digest(value.getBytes(StandardCharsets.UTF_8));
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException("SHA-256 unavailable", ex);
        }
    }
}
