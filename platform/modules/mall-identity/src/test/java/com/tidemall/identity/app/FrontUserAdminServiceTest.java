package com.tidemall.identity.app;

import com.tidemall.common.core.BizException;
import com.tidemall.common.core.CommonErrorCode;
import com.tidemall.identity.api.AuthErrorCode;
import com.tidemall.identity.api.FrontUserAdminApi;
import com.tidemall.identity.domain.AppUser;
import com.tidemall.identity.domain.AppUserRepository;
import com.tidemall.identity.domain.Credential;
import com.tidemall.identity.domain.CredentialRepository;
import com.tidemall.identity.domain.RefreshTokenRepository;
import com.tidemall.identity.domain.FrontUserSearchRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;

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
class FrontUserAdminServiceTest {

    @Mock
    private FrontUserSearchRepository searchRepository;
    @Mock
    private AppUserRepository users;
    @Mock
    private CredentialRepository credentials;
    @Mock
    private PasswordHasher hasher;
    @Mock
    private RefreshTokenRepository refreshTokens;

    private FrontUserAdminService service;

    @BeforeEach
    void setUp() {
        service = new FrontUserAdminService(searchRepository, users, credentials, hasher, refreshTokens);
    }

    @Test
    void searchMapsLoginNameStatusAndForcedFlag() {
        AppUser user = AppUser.passwordUser("buyer.demo");
        Credential credential = Credential.register(user.getId(), "buyer.demo", "$2a$10$hash");
        credential.requirePasswordChange();
        when(searchRepository.search("buyer", "ACTIVE", PageRequest.of(0, 10)))
                .thenReturn(new PageImpl<>(List.of(user)));
        when(credentials.findByIds(List.of(user.getId()))).thenReturn(List.of(credential));

        var page = service.search("buyer", "ACTIVE", 1, 10);

        assertThat(page.total()).isEqualTo(1);
        var item = page.items().get(0);
        assertThat(item.loginName()).isEqualTo("buyer.demo");
        assertThat(item.status()).isEqualTo("ACTIVE");
        assertThat(item.mustChangePassword()).isTrue();
        assertThat(item.inviteCode()).isNotBlank();
    }

    @Test
    void updateStatusFreezesAccount() {
        UUID userId = UUID.randomUUID();
        AppUser user = AppUser.create("0x0000000000000000000000000000000000000001");
        when(users.findById(userId)).thenReturn(Optional.of(user));
        when(users.save(any(AppUser.class))).thenAnswer(inv -> inv.getArgument(0));
        when(credentials.findById(userId)).thenReturn(Optional.empty());

        FrontUserAdminApi.FrontUserView view = service.updateStatus(userId, "FROZEN");

        assertThat(view.status()).isEqualTo("FROZEN");
        verify(users).save(user);
    }

    @Test
    void updateStatusRejectsUnsupportedValue() {
        UUID userId = UUID.randomUUID();

        assertThatThrownBy(() -> service.updateStatus(userId, "CLOSED"))
                .isInstanceOfSatisfying(BizException.class,
                        ex -> assertThat(ex.errorCode()).isEqualTo(CommonErrorCode.VALIDATION_FAILED));
        verify(users, never()).save(any());
    }

    @Test
    void resetPasswordForcesChange() {
        UUID userId = UUID.randomUUID();
        Credential credential = Credential.register(userId, "buyer.demo", "$2a$10$old");
        when(credentials.findByIdForUpdate(userId)).thenReturn(Optional.of(credential));
        when(hasher.hash("tempPass1")).thenReturn("$2a$10$temp");
        when(credentials.save(any(Credential.class))).thenAnswer(inv -> inv.getArgument(0));

        service.resetPassword(userId, "tempPass1");

        ArgumentCaptor<Credential> captor = ArgumentCaptor.forClass(Credential.class);
        verify(credentials).save(captor.capture());
        assertThat(captor.getValue().getPasswordHash()).isEqualTo("$2a$10$temp");
        assertThat(captor.getValue().isMustChangePassword()).isTrue();
    }

    @Test
    void resetPasswordRejectsUserWithoutCredential() {
        UUID userId = UUID.randomUUID();
        when(credentials.findByIdForUpdate(userId)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.resetPassword(userId, "tempPass1"))
                .isInstanceOfSatisfying(BizException.class,
                        ex -> assertThat(ex.errorCode()).isEqualTo(AuthErrorCode.USER_NOT_FOUND));
    }
}
