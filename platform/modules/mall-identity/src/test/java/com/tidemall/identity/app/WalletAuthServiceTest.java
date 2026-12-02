package com.tidemall.identity.app;

import com.tidemall.common.core.BizException;
import com.tidemall.common.security.JwtProperties;
import com.tidemall.common.security.JwtService;
import com.tidemall.common.security.WalletSignatureVerifier;
import com.tidemall.identity.api.AuthApi.TokenResponse;
import com.tidemall.identity.api.AuthErrorCode;
import com.tidemall.identity.domain.AppUser;
import com.tidemall.identity.domain.AppUserRepository;
import com.tidemall.identity.domain.RefreshToken;
import com.tidemall.identity.domain.RefreshTokenRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.redis.core.StringRedisTemplate;

import java.time.Duration;
import java.time.Instant;
import java.util.Arrays;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyString;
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
    private JwtService jwtService;

    @Mock
    private WalletSignatureVerifier signatureVerifier;

    @Mock
    private AppUserRepository users;

    @Mock
    private RefreshTokenRepository refreshTokens;

    private WalletAuthService service;

    @BeforeEach
    void setUp() {
        AuthProperties authProperties = new AuthProperties();
        JwtProperties jwtProperties = new JwtProperties();
        jwtProperties.setRefreshTtl(Duration.ofDays(30));
        service = new WalletAuthService(redis, authProperties, jwtProperties, jwtService,
                signatureVerifier, users, refreshTokens);
    }

    @Test
    void rotatesTokenAndInheritsDeviceWhenRequestDoesNotSpecifyOne() {
        AppUser user = AppUser.create(WALLET);
        RefreshToken stored = activeToken(user.getId(), "device-a");
        when(refreshTokens.findByTokenHash(any(byte[].class))).thenReturn(Optional.of(stored));
        when(refreshTokens.revokeIfActive(eq(stored.getId()), any(Instant.class))).thenReturn(true);
        when(users.findById(user.getId())).thenReturn(Optional.of(user));
        when(jwtService.issueAccessToken(anyString(), anyString(), anyList(), any())).thenReturn("access-token");
        when(jwtService.accessTtlSeconds()).thenReturn(900L);

        TokenResponse response = service.refresh("raw-refresh-token", null);

        assertThat(response.accessToken()).isEqualTo("access-token");
        assertThat(response.refreshToken()).isNotBlank().isNotEqualTo("raw-refresh-token");
        assertThat(response.expiresInSeconds()).isEqualTo(900L);
        verify(refreshTokens).revokeIfActive(eq(stored.getId()), any(Instant.class));

        RefreshToken rotated = captureSavedToken();
        assertThat(rotated.getDeviceId()).isEqualTo("device-a");
        assertThat(rotated.getUserId()).isEqualTo(user.getId());
        assertThat(rotated.isRevoked()).isFalse();
        assertThat(Arrays.equals(rotated.getTokenHash(), stored.getTokenHash())).isFalse();
    }

    @Test
    void usesRequestedDeviceIdOnRotation() {
        AppUser user = AppUser.create(WALLET);
        RefreshToken stored = activeToken(user.getId(), "device-a");
        when(refreshTokens.findByTokenHash(any(byte[].class))).thenReturn(Optional.of(stored));
        when(refreshTokens.revokeIfActive(eq(stored.getId()), any(Instant.class))).thenReturn(true);
        when(users.findById(user.getId())).thenReturn(Optional.of(user));
        when(jwtService.issueAccessToken(anyString(), anyString(), anyList(), any())).thenReturn("access-token");
        when(jwtService.accessTtlSeconds()).thenReturn(900L);

        service.refresh("raw-refresh-token", "device-b");

        assertThat(captureSavedToken().getDeviceId()).isEqualTo("device-b");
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
        verify(refreshTokens, never()).save(any());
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
        verify(refreshTokens, never()).save(any());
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
        verify(refreshTokens, never()).save(any());
        verify(users, never()).findById(any());
    }

    private RefreshToken activeToken(UUID userId, String deviceId) {
        return RefreshToken.issue(userId, new byte[]{1, 2, 3}, deviceId, Duration.ofDays(1));
    }

    private RefreshToken captureSavedToken() {
        ArgumentCaptor<RefreshToken> captor = ArgumentCaptor.forClass(RefreshToken.class);
        verify(refreshTokens).save(captor.capture());
        return captor.getValue();
    }
}
