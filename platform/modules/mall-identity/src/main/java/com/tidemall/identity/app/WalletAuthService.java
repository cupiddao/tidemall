package com.tidemall.identity.app;

import com.tidemall.common.core.BizException;
import com.tidemall.common.core.CommonErrorCode;
import com.tidemall.common.security.WalletSignatureVerifier;
import com.tidemall.identity.api.AuthApi;
import com.tidemall.identity.api.AuthErrorCode;
import com.tidemall.identity.domain.AppUser;
import com.tidemall.identity.domain.AppUserRepository;
import com.tidemall.identity.domain.LoginMessage;
import com.tidemall.identity.domain.RefreshToken;
import com.tidemall.identity.domain.RefreshTokenRepository;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Instant;
import java.util.HexFormat;
import java.util.Locale;
import java.util.UUID;

@Service
public class WalletAuthService implements AuthApi {

    private static final String NONCE_KEY_PREFIX = "auth:nonce:";
    private static final SecureRandom RANDOM = new SecureRandom();

    private final StringRedisTemplate redis;
    private final AuthProperties authProperties;
    private final WalletSignatureVerifier signatureVerifier;
    private final AppUserRepository users;
    private final RefreshTokenRepository refreshTokens;
    private final UserNoAllocator userNoAllocator;
    private final TokenIssuer tokenIssuer;
    private final ReferralService referralService;

    public WalletAuthService(StringRedisTemplate redis,
                             AuthProperties authProperties,
                             WalletSignatureVerifier signatureVerifier,
                             AppUserRepository users,
                             RefreshTokenRepository refreshTokens,
                             TokenIssuer tokenIssuer,
                             ReferralService referralService, UserNoAllocator userNoAllocator) {
        this.redis = redis;
        this.authProperties = authProperties;
        this.signatureVerifier = signatureVerifier;
        this.users = users;
        this.refreshTokens = refreshTokens;
        this.userNoAllocator = userNoAllocator;
        this.tokenIssuer = tokenIssuer;
        this.referralService = referralService;
    }

    @Override
    public NonceResponse requestNonce(String address, long chainId) {
        String wallet = normalize(address);
        String nonce = HexFormat.of().formatHex(randomBytes(16));
        Instant issuedAt = Instant.now();
        Instant expiresAt = issuedAt.plus(authProperties.getNonceTtl());
        String message = LoginMessage.build(wallet, nonce, chainId, authProperties.getDomain(), issuedAt, expiresAt);
        redis.opsForValue().set(nonceKey(chainId, wallet), message, authProperties.getNonceTtl());
        return new NonceResponse(nonce, message, expiresAt);
    }

    @Override
    public TokenResponse verify(VerifyRequest request) {
        String wallet = normalize(request.address());
        String key = nonceKey(request.chainId(), wallet);
        String message = redis.opsForValue().get(key);
        if (message == null) {
            throw new BizException(AuthErrorCode.NONCE_EXPIRED, "nonce not found or expired");
        }
        if (!Boolean.TRUE.equals(redis.delete(key))) {
            throw new BizException(AuthErrorCode.NONCE_EXPIRED, "nonce already used");
        }
        if (!message.contains("Nonce: " + request.nonce() + "\n")) {
            throw new BizException(AuthErrorCode.NONCE_EXPIRED, "nonce does not match the issued message");
        }
        String recovered = signatureVerifier.recoverAddress(message, request.signature());
        if (!recovered.equalsIgnoreCase(wallet)) {
            throw new BizException(AuthErrorCode.WALLET_MISMATCH, "signature does not match the claimed wallet");
        }
        AppUser user = users.findByPrimaryWallet(wallet).orElseGet(() -> createWalletUser(wallet,
                request.inviteCode()));
        if (!"ACTIVE".equals(user.getStatus())) {
            throw new BizException(AuthErrorCode.ACCOUNT_DISABLED, "账号已被停用，请联系平台客服");
        }
        return tokenIssuer.issue(user, request.deviceId());
    }

    @Override
    @Transactional(noRollbackFor = BizException.class)
    public TokenResponse refresh(String refreshToken, String deviceId) {
        Instant now = Instant.now();
        RefreshToken stored = refreshTokens.findByTokenHash(sha256(refreshToken))
                .orElseThrow(() -> new BizException(AuthErrorCode.TOKEN_INVALID, "refresh token not found"));
        if (stored.isRevoked()) {
            refreshTokens.revokeAllForUser(stored.getUserId(), now);
            throw new BizException(AuthErrorCode.TOKEN_REUSED, "refresh token reuse detected, all sessions revoked");
        }
        if (stored.isExpired(now)) {
            throw new BizException(AuthErrorCode.TOKEN_INVALID, "refresh token expired");
        }
        // Conditional update is the single source of truth: concurrent refreshes of the
        // same token race here and only one caller observes the NULL -> :now transition.
        if (!refreshTokens.revokeIfActive(stored.getId(), now)) {
            refreshTokens.revokeAllForUser(stored.getUserId(), now);
            throw new BizException(AuthErrorCode.TOKEN_REUSED, "refresh token reuse detected, all sessions revoked");
        }
        AppUser user = users.findById(stored.getUserId())
                .orElseThrow(() -> new BizException(AuthErrorCode.TOKEN_INVALID, "user not found"));
        if (!"ACTIVE".equals(user.getStatus())) {
            refreshTokens.revokeAllForUser(user.getId(), now);
            throw new BizException(AuthErrorCode.ACCOUNT_DISABLED, "账号已被停用，请联系平台客服");
        }
        String effectiveDevice = deviceId != null ? deviceId : stored.getDeviceId();
        return tokenIssuer.issue(user, effectiveDevice);
    }

    @Override
    @Transactional
    public void logout(String refreshToken) {
        refreshTokens.findByTokenHash(sha256(refreshToken)).ifPresent(RefreshToken::revoke);
    }

    private AppUser createWalletUser(String wallet, String inviteCode) {
        AppUser user = AppUser.create(wallet);
        user.assignUserNo(userNoAllocator.next());
        referralService.attachOnCreate(user, inviteCode);
        return users.save(user);
    }

    private String normalize(String address) {
        if (address == null || !address.matches("(?i)^0x[0-9a-f]{40}$")) {
            throw new BizException(CommonErrorCode.VALIDATION_FAILED, "invalid wallet address");
        }
        return address.toLowerCase(Locale.ROOT);
    }

    private String nonceKey(long chainId, String wallet) {
        return NONCE_KEY_PREFIX + chainId + ":" + wallet;
    }

    private byte[] randomBytes(int size) {
        byte[] bytes = new byte[size];
        RANDOM.nextBytes(bytes);
        return bytes;
    }

    private byte[] sha256(String value) {
        try {
            return MessageDigest.getInstance("SHA-256").digest(value.getBytes(StandardCharsets.UTF_8));
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException("SHA-256 unavailable", ex);
        }
    }
}
