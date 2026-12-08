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
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class PasswordAuthServiceTest {

    @Mock
    private AppUserRepository users;
    @Mock
    private CredentialRepository credentials;
    @Mock
    private PasswordHasher hasher;
    @Mock
    private RefreshTokenRepository refreshTokens;
    @Mock
    private UserNoAllocator userNoAllocator;
    @Mock
    private TokenIssuer tokenIssuer;
    @Mock
    private ReferralService referralService;

    private PasswordAuthService service;

    @BeforeEach
    void setUp() {
        service = new PasswordAuthService(users, credentials, hasher, tokenIssuer, referralService, refreshTokens, userNoAllocator);
    }

    @Test
    void registerStoresLowercasedNameAndBcryptHash() {
        AppUser user = AppUser.passwordUser("alice");
        AuthApi.TokenResponse issued = response(user);
        when(credentials.existsByLoginName("alice")).thenReturn(false);
        when(users.save(any(AppUser.class))).thenReturn(user);
        when(hasher.hash("secret123")).thenReturn("$2a$10$hash");
        when(credentials.save(any(Credential.class))).thenAnswer(inv -> inv.getArgument(0));
        when(tokenIssuer.issue(any(AppUser.class), any())).thenReturn(issued);

        AuthApi.TokenResponse response = service.register(
                new PasswordAuthApi.RegisterRequest("Alice", "secret123", null, "INVITE01", "web"));

        assertThat(response).isSameAs(issued);
        ArgumentCaptor<Credential> captor = ArgumentCaptor.forClass(Credential.class);
        verify(credentials).save(captor.capture());
        assertThat(captor.getValue().getLoginName()).isEqualTo("alice");
        assertThat(captor.getValue().getPasswordHash()).isEqualTo("$2a$10$hash");
        assertThat(captor.getValue().getUserId()).isEqualTo(user.getId());
        verify(tokenIssuer).issue(user, "web");
        verify(referralService).attachOnCreate(any(AppUser.class), any());
    }

    @Test
    void registerRejectsDuplicateLoginName() {
        when(credentials.existsByLoginName("alice")).thenReturn(true);

        assertThatThrownBy(() -> service.register(
                new PasswordAuthApi.RegisterRequest("Alice", "secret123", null, "INVITE01", "web")))
                .isInstanceOfSatisfying(BizException.class,
                        ex -> assertThat(ex.errorCode()).isEqualTo(AuthErrorCode.LOGIN_NAME_TAKEN));

        verify(users, never()).save(any());
    }

    @Test
    void registerPassesInviteCodeToReferralBinding() {
        AppUser user = AppUser.passwordUser("carol");
        when(credentials.existsByLoginName("carol")).thenReturn(false);
        when(users.save(any(AppUser.class))).thenReturn(user);
        when(hasher.hash("secret123")).thenReturn("$2a$10$hash");
        when(credentials.save(any(Credential.class))).thenAnswer(inv -> inv.getArgument(0));
        when(tokenIssuer.issue(any(AppUser.class), any())).thenReturn(response(user));

        service.register(new PasswordAuthApi.RegisterRequest("carol", "secret123", null, "INVITE01", "web"));

        verify(referralService).attachOnCreate(any(AppUser.class), org.mockito.ArgumentMatchers.eq("INVITE01"));
    }

    @Test
    void loginIssuesTokensAndResetsFailureState() {
        UUID userId = UUID.randomUUID();
        AppUser user = AppUser.passwordUser("alice");
        Credential credential = Credential.register(userId, "alice", "$2a$10$hash");
        AuthApi.TokenResponse issued = response(user);
        when(credentials.findByLoginName("alice")).thenReturn(Optional.of(credential));
        when(hasher.matches("secret123", "$2a$10$hash")).thenReturn(true);
        when(users.findById(userId)).thenReturn(Optional.of(user));
        when(tokenIssuer.issue(user, "web")).thenReturn(issued);

        AuthApi.TokenResponse response = service.login(
                new PasswordAuthApi.PasswordLoginRequest("Alice", "secret123", "web"));

        assertThat(response).isSameAs(issued);
        assertThat(credential.getLastLoginAt()).isNotNull();
        assertThat(credential.getFailedAttempts()).isZero();
        verify(credentials).save(credential);
    }

    @Test
    void loginWithWrongPasswordCountsFailure() {
        UUID userId = UUID.randomUUID();
        Credential credential = Credential.register(userId, "alice", "$2a$10$hash");
        when(credentials.findByLoginName("alice")).thenReturn(Optional.of(credential));
        when(hasher.matches("wrong-pass", "$2a$10$hash")).thenReturn(false);
        when(credentials.save(any(Credential.class))).thenAnswer(inv -> inv.getArgument(0));

        assertThatThrownBy(() -> service.login(
                new PasswordAuthApi.PasswordLoginRequest("alice", "wrong-pass", "web")))
                .isInstanceOfSatisfying(BizException.class,
                        ex -> assertThat(ex.errorCode()).isEqualTo(AuthErrorCode.INVALID_CREDENTIALS));

        assertThat(credential.getFailedAttempts()).isEqualTo(1);
        verify(tokenIssuer, never()).issue(any(), any());
    }

    @Test
    void fiveFailuresLockTheAccount() {
        UUID userId = UUID.randomUUID();
        Credential credential = Credential.register(userId, "alice", "$2a$10$hash");
        when(credentials.findByLoginName("alice")).thenReturn(Optional.of(credential));
        when(hasher.matches(any(), any())).thenReturn(false);
        when(credentials.save(any(Credential.class))).thenAnswer(inv -> inv.getArgument(0));

        for (int attempt = 1; attempt <= Credential.MAX_FAILED_ATTEMPTS; attempt++) {
            assertThatThrownBy(() -> service.login(
                    new PasswordAuthApi.PasswordLoginRequest("alice", "wrong-pass", "web")))
                    .isInstanceOf(BizException.class);
        }

        assertThat(credential.isLocked(Instant.now())).isTrue();

        assertThatThrownBy(() -> service.login(
                new PasswordAuthApi.PasswordLoginRequest("alice", "secret123", "web")))
                .isInstanceOfSatisfying(BizException.class,
                        ex -> assertThat(ex.errorCode()).isEqualTo(AuthErrorCode.ACCOUNT_LOCKED));
    }

    @Test
    void changePasswordVerifiesOldPasswordAndClearsForcedFlag() {
        UUID userId = UUID.randomUUID();
        Credential credential = Credential.register(userId, "alice", "$2a$10$old");
        credential.requirePasswordChange();
        when(credentials.findByIdForUpdate(userId)).thenReturn(Optional.of(credential));
        when(hasher.matches("secret123", "$2a$10$old")).thenReturn(true);
        when(hasher.hash("newSecret1")).thenReturn("$2a$10$new");
        when(credentials.save(any(Credential.class))).thenAnswer(inv -> inv.getArgument(0));

        service.changePassword(userId, new PasswordAuthApi.ChangePasswordCommand("secret123", "newSecret1"));

        assertThat(credential.getPasswordHash()).isEqualTo("$2a$10$new");
        assertThat(credential.isMustChangePassword()).isFalse();
        verify(credentials).save(credential);
    }

    @Test
    void changePasswordRejectsWrongOldPassword() {
        UUID userId = UUID.randomUUID();
        Credential credential = Credential.register(userId, "alice", "$2a$10$old");
        when(credentials.findByIdForUpdate(userId)).thenReturn(Optional.of(credential));
        when(hasher.matches("wrong-old", "$2a$10$old")).thenReturn(false);
        when(credentials.save(any(Credential.class))).thenAnswer(inv -> inv.getArgument(0));

        assertThatThrownBy(() -> service.changePassword(userId,
                new PasswordAuthApi.ChangePasswordCommand("wrong-old", "newSecret1")))
                .isInstanceOfSatisfying(BizException.class,
                        ex -> assertThat(ex.errorCode()).isEqualTo(AuthErrorCode.INVALID_CREDENTIALS));
        assertThat(credential.getPasswordHash()).isEqualTo("$2a$10$old");
        assertThat(credential.getFailedAttempts()).isEqualTo(1);
    }

    @Test
    void frozenAccountCannotLogin() {
        UUID userId = UUID.randomUUID();
        AppUser user = AppUser.passwordUser("alice");
        user.changeStatus("FROZEN");
        Credential credential = Credential.register(userId, "alice", "$2a$10$hash");
        when(credentials.findByLoginName("alice")).thenReturn(Optional.of(credential));
        when(hasher.matches("secret123", "$2a$10$hash")).thenReturn(true);
        when(users.findById(userId)).thenReturn(Optional.of(user));

        assertThatThrownBy(() -> service.login(
                new PasswordAuthApi.PasswordLoginRequest("alice", "secret123", "web")))
                .isInstanceOfSatisfying(BizException.class,
                        ex -> assertThat(ex.errorCode()).isEqualTo(AuthErrorCode.ACCOUNT_DISABLED));
        verify(tokenIssuer, never()).issue(any(), any());
    }

    @Test
    void unknownAccountBurnsTimeAndRejects() {
        when(credentials.findByLoginName("ghost")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.login(
                new PasswordAuthApi.PasswordLoginRequest("ghost", "whatever", "web")))
                .isInstanceOfSatisfying(BizException.class,
                        ex -> assertThat(ex.errorCode()).isEqualTo(AuthErrorCode.INVALID_CREDENTIALS));

        verify(hasher).burnTime("whatever");
        verify(tokenIssuer, never()).issue(any(), any());
    }

    private static AuthApi.TokenResponse response(AppUser user) {
        return new AuthApi.TokenResponse("access", "refresh", 900L,
                new AuthApi.UserView(user.getId(), user.getUserNo(), null, user.getNickname(), null, List.of("BUYER")), false);
    }
}
