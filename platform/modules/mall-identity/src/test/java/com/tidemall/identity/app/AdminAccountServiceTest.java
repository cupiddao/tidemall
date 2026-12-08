package com.tidemall.identity.app;

import com.tidemall.common.core.BizException;
import com.tidemall.identity.api.AdminAccountApi;
import com.tidemall.identity.api.AuthErrorCode;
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
class AdminAccountServiceTest {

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

    private AdminAccountService service;

    @BeforeEach
    void setUp() {
        service = new AdminAccountService(users, credentials, hasher, refreshTokens, userNoAllocator);
    }

    @Test
    void createsAdminWithRoleAndForcedPasswordChange() {
        when(credentials.existsByLoginName("ops.lead")).thenReturn(false);
        when(users.save(any(AppUser.class))).thenAnswer(inv -> inv.getArgument(0));
        when(hasher.hash("secret123")).thenReturn("$2a$10$hash");
        when(credentials.save(any(Credential.class))).thenAnswer(inv -> inv.getArgument(0));

        AdminAccountApi.AdminAccountView view = service.createAdmin(
                new AdminAccountApi.CreateAdminCommand("ops.lead", "secret123", "PLATFORM_FINANCE"));

        assertThat(view.loginName()).isEqualTo("ops.lead");
        assertThat(view.roles()).contains("PLATFORM_FINANCE");
        assertThat(view.mustChangePassword()).isTrue();

        ArgumentCaptor<Credential> captor = ArgumentCaptor.forClass(Credential.class);
        verify(credentials).save(captor.capture());
        assertThat(captor.getValue().getLoginName()).isEqualTo("ops.lead");
        assertThat(captor.getValue().getPasswordHash()).isEqualTo("$2a$10$hash");
        assertThat(captor.getValue().isMustChangePassword()).isTrue();
    }

    @Test
    void rejectsDuplicateAdminLoginName() {
        when(credentials.existsByLoginName("ops.lead")).thenReturn(true);

        assertThatThrownBy(() -> service.createAdmin(
                new AdminAccountApi.CreateAdminCommand("ops.lead", "secret123", "PLATFORM_ADMIN")))
                .isInstanceOfSatisfying(BizException.class,
                        ex -> assertThat(ex.errorCode()).isEqualTo(AuthErrorCode.LOGIN_NAME_TAKEN));
        verify(users, never()).save(any());
    }

    @Test
    void forcePasswordChangeMarksCredential() {
        UUID userId = UUID.randomUUID();
        Credential credential = Credential.register(userId, "ops.lead", "$2a$10$hash");
        when(credentials.findByIdForUpdate(userId)).thenReturn(Optional.of(credential));
        when(credentials.save(any(Credential.class))).thenAnswer(inv -> inv.getArgument(0));

        service.forcePasswordChange(userId);

        assertThat(credential.isMustChangePassword()).isTrue();
        verify(credentials).save(credential);
    }

    @Test
    void resetPasswordReplacesHashAndForcesChange() {
        UUID userId = UUID.randomUUID();
        Credential credential = Credential.register(userId, "ops.lead", "$2a$10$old");
        when(credentials.findByIdForUpdate(userId)).thenReturn(Optional.of(credential));
        when(hasher.hash("tempPass1")).thenReturn("$2a$10$temp");
        when(credentials.save(any(Credential.class))).thenAnswer(inv -> inv.getArgument(0));

        service.resetPassword(userId, new AdminAccountApi.ResetPasswordCommand("tempPass1"));

        assertThat(credential.getPasswordHash()).isEqualTo("$2a$10$temp");
        assertThat(credential.isMustChangePassword()).isTrue();
    }

    @Test
    void listsAdminsWithLoginNameAndFlags() {
        AppUser admin = AppUser.passwordUser("ops.lead");
        admin.grantRole("PLATFORM_ADMIN");
        Credential credential = Credential.register(admin.getId(), "ops.lead", "$2a$10$hash");
        credential.requirePasswordChange();
        when(users.findByRoleIn(List.of("PLATFORM_ADMIN", "PLATFORM_FINANCE", "PLATFORM_SUPPORT")))
                .thenReturn(List.of(admin));
        when(credentials.findByIds(List.of(admin.getId()))).thenReturn(List.of(credential));

        List<AdminAccountApi.AdminAccountView> admins = service.listAdmins();

        assertThat(admins).hasSize(1);
        assertThat(admins.get(0).loginName()).isEqualTo("ops.lead");
        assertThat(admins.get(0).roles()).contains("PLATFORM_ADMIN");
        assertThat(admins.get(0).mustChangePassword()).isTrue();
    }
}
