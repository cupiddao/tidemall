package com.tidemall.identity.app;

import com.tidemall.common.security.JwtProperties;
import com.tidemall.common.security.JwtService;
import com.tidemall.identity.api.AuthApi;
import com.tidemall.identity.domain.AppUser;
import com.tidemall.identity.domain.RefreshToken;
import com.tidemall.identity.domain.CredentialRepository;
import com.tidemall.identity.domain.RefreshTokenRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Duration;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class TokenIssuerTest {

    private static final String WALLET = "0x0000000000000000000000000000000000000001";

    @Mock
    private JwtService jwtService;

    @Mock
    private RefreshTokenRepository refreshTokens;
    @Mock
    private CredentialRepository credentials;

    private TokenIssuer issuer;

    @BeforeEach
    void setUp() {
        JwtProperties properties = new JwtProperties();
        properties.setRefreshTtl(Duration.ofDays(30));
        issuer = new TokenIssuer(jwtService, properties, refreshTokens, credentials);
    }

    @Test
    void issuesAccessAndHashedRefreshToken() {
        AppUser user = AppUser.create(WALLET);
        when(jwtService.issueAccessToken(eq(user.getId().toString()), eq(WALLET), anyList(), isNull()))
                .thenReturn("access-token");
        when(jwtService.accessTtlSeconds()).thenReturn(900L);

        AuthApi.TokenResponse response = issuer.issue(user, "device-a");

        assertThat(response.accessToken()).isEqualTo("access-token");
        assertThat(response.refreshToken()).isNotBlank();
        assertThat(response.expiresInSeconds()).isEqualTo(900L);
        assertThat(response.user().wallet()).isEqualTo(WALLET);
        assertThat(response.user().roles()).contains("BUYER");

        ArgumentCaptor<RefreshToken> captor = ArgumentCaptor.forClass(RefreshToken.class);
        verify(refreshTokens).save(captor.capture());
        RefreshToken stored = captor.getValue();
        assertThat(stored.getUserId()).isEqualTo(user.getId());
        assertThat(stored.getDeviceId()).isEqualTo("device-a");
        assertThat(stored.isRevoked()).isFalse();
        assertThat(stored.isExpired(java.time.Instant.now())).isFalse();
    }

    @Test
    void passwordUserWithoutWalletGetsNullWalletClaimAndView() {
        AppUser user = AppUser.passwordUser("alice");
        when(jwtService.issueAccessToken(eq(user.getId().toString()), isNull(), anyList(), isNull()))
                .thenReturn("access-token");
        when(jwtService.accessTtlSeconds()).thenReturn(900L);

        AuthApi.TokenResponse response = issuer.issue(user, null);

        assertThat(response.user().wallet()).isNull();
        assertThat(response.user().nickname()).isEqualTo("alice");
        assertThat(response.user().roles()).containsExactly("BUYER");
        verify(jwtService).issueAccessToken(anyString(), isNull(), anyList(), isNull());
        verify(refreshTokens).save(any(RefreshToken.class));
    }
}
