package com.tidemall.identity.app;

import com.tidemall.common.core.BizException;
import com.tidemall.common.security.WalletSignatureVerifier;
import com.tidemall.identity.api.AuthApi;
import com.tidemall.identity.api.AuthApi.TokenResponse;
import com.tidemall.identity.api.AuthErrorCode;
import com.tidemall.identity.domain.AppUser;
import com.tidemall.identity.domain.AppUserRepository;
import com.tidemall.identity.domain.RefreshToken;
import com.tidemall.identity.domain.RefreshTokenRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.redis.core.StringRedisTemplate;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class WalletAuthServiceTest {

    private static final String WALLET = "0x0000000000000000000000000000000000000001";

    @Mock
    private StringRedisTemplate redis;

    @Mock
    private WalletSignatureVerifier signatureVerifier;

    @Mock
    private AppUserRepository users;

    @Mock
    private RefreshTokenRepository refreshTokens;
    @Mock
    private UserNoAllocator userNoAllocator;

    @Mock
    private TokenIssuer tokenIssuer;
    @Mock
    private ReferralService referralService;

    private WalletAuthService service;

    @BeforeEach
    void setUp() {
        service = new WalletAuthService(redis, new AuthProperties(), signatureVerifier, users,
                refreshTokens, tokenIssuer, referralService, userNoAllocator);
    }

    @Test
    void rotatesTokenAndInheritsDeviceWhenRequestDoesNotSpecifyOne() {
        AppUser user = AppUser.create(WALLET);
        RefreshToken stored = activeToken(user.getId(), "device-a");
        TokenResponse issued = new TokenResponse("access-token", "refresh-token", 900L, view(user), false);
        when(refreshTokens.findByTokenHash(any(byte[].class))).thenReturn(Optional.of(stored));
        when(refreshTokens.revokeIfActive(eq(stored.getId()), any(Instant.class))).thenReturn(true);
        when(users.findById(user.getId())).thenReturn(Optional.of(user));
        when(tokenIssuer.issue(user, "device-a")).thenReturn(issued);

        TokenResponse response = service.refresh("raw-refresh-token", null);

        assertThat(response).isSameAs(issued);
        verify(refreshTokens).revokeIfActive(eq(stored.getId()), any(Instant.class));
        verify(tokenIssuer).issue(user, "device-a");
        assertThat(stored.isRevoked()).isFalse();
    }

    @Test
    void usesRequestedDeviceIdOnRotation() {
        AppUser user = AppUser.create(WALLET);
        RefreshToken stored = activeToken(user.getId(), "device-a");
        when(refreshTokens.findByTokenHash(any(byte[].class))).thenReturn(Optional.of(stored));
        when(refreshTokens.revokeIfActive(eq(stored.getId()), any(Instant.class))).thenReturn(true);
        when(users.findById(user.getId())).thenReturn(Optional.of(user));
        when(tokenIssuer.issue(any(AppUser.class), eq("device-b")))
                .thenReturn(new TokenResponse("access", "refresh", 900L, view(user), false));

        service.refresh("raw-refresh-token", "device-b");

        verify(tokenIssuer).issue(user, "device-b");
    }

    @Test
    void rejectsReuseOfAlreadyRevokedTokenAndRevokesAllSessions() {
        AppUser user = AppUser.create(WALLET);
        RefreshToken stored = activeToken(user.getId(), "device-a");
        stored.revoke();
        when(refreshTokens.findByTokenHash(any(byte[].class))).thenReturn(Optional.of(stored));

        assertThatThrownBy(() -> service.refresh("raw-refresh-token", null))
                .isInstanceOfSatisfying(BizException.class,
                        ex -> assertThat(ex.errorCode()).isEqualTo(AuthErrorCode.TOKEN_REUSED));

        verify(refreshTokens).revokeAllForUser(eq(user.getId()), any(Instant.class));
        verify(refreshTokens, never()).revokeIfActive(any(), any());
        verify(tokenIssuer, never()).issue(any(), any());
        verify(users, never()).findById(any());
    }

    @Test
    void rejectsRotationWhenConditionalUpdateLosesTheRace() {
        AppUser user = AppUser.create(WALLET);
        RefreshToken stored = activeToken(user.getId(), "device-a");
        when(refreshTokens.findByTokenHash(any(byte[].class))).thenReturn(Optional.of(stored));
        when(refreshTokens.revokeIfActive(eq(stored.getId()), any(Instant.class))).thenReturn(false);

        assertThatThrownBy(() -> service.refresh("raw-refresh-token", null))
                .isInstanceOfSatisfying(BizException.class,
                        ex -> assertThat(ex.errorCode()).isEqualTo(AuthErrorCode.TOKEN_REUSED));

        verify(refreshTokens).revokeIfActive(eq(stored.getId()), any(Instant.class));
        verify(refreshTokens).revokeAllForUser(eq(user.getId()), any(Instant.class));
        verify(tokenIssuer, never()).issue(any(), any());
        verify(users, never()).findById(any());
    }

    @Test
    void rejectsExpiredTokenWithoutIssuingNewTokens() {
        AppUser user = AppUser.create(WALLET);
        RefreshToken expired = RefreshToken.issue(user.getId(), new byte[]{9}, "device-a", Duration.ofSeconds(-1));
        when(refreshTokens.findByTokenHash(any(byte[].class))).thenReturn(Optional.of(expired));

        assertThatThrownBy(() -> service.refresh("raw-refresh-token", null))
                .isInstanceOfSatisfying(BizException.class,
                        ex -> assertThat(ex.errorCode()).isEqualTo(AuthErrorCode.TOKEN_INVALID));

        verify(refreshTokens, never()).revokeIfActive(any(), any());
        verify(refreshTokens, never()).revokeAllForUser(any(), any());
        verify(tokenIssuer, never()).issue(any(), any());
        verify(users, never()).findById(any());
    }

    private RefreshToken activeToken(UUID userId, String deviceId) {
        return RefreshToken.issue(userId, new byte[]{1, 2, 3}, deviceId, Duration.ofDays(1));
    }

    private static AuthApi.UserView view(AppUser user) {
        return new AuthApi.UserView(user.getId(), user.getUserNo(), user.getPrimaryWallet(), user.getNickname(),
                user.getAvatarUrl(), List.copyOf(user.getRoles()));
    }
}
