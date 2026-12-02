package com.tidemall.identity.app;

import com.tidemall.common.core.BizException;
import com.tidemall.identity.api.AuthErrorCode;
import com.tidemall.identity.api.PaymentPasswordApi;
import com.tidemall.identity.domain.PaymentPassword;
import com.tidemall.identity.domain.PaymentPasswordRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class PaymentPasswordServiceTest {

    @Mock
    private PaymentPasswordRepository passwords;
    @Mock
    private PasswordHasher hasher;

    private PaymentPasswordService service;
    private final UUID userId = UUID.randomUUID();

    @BeforeEach
    void setUp() {
        service = new PaymentPasswordService(passwords, hasher);
    }

    @Test
    void setsPasswordWhenAbsent() {
        when(passwords.findById(userId)).thenReturn(Optional.empty());
        when(hasher.hash("123456")).thenReturn("$2a$10$pin");

        service.set(userId, new PaymentPasswordApi.SetCommand("123456"));

        ArgumentCaptor<PaymentPassword> captor = ArgumentCaptor.forClass(PaymentPassword.class);
        verify(passwords).save(captor.capture());
        assertThat(captor.getValue().getUserId()).isEqualTo(userId);
        assertThat(captor.getValue().getPasswordHash()).isEqualTo("$2a$10$pin");
    }

    @Test
    void rejectsSecondSet() {
        when(passwords.findById(userId))
                .thenReturn(Optional.of(PaymentPassword.create(userId, "$2a$10$pin")));

        assertThatThrownBy(() -> service.set(userId, new PaymentPasswordApi.SetCommand("123456")))
                .isInstanceOfSatisfying(BizException.class,
                        ex -> assertThat(ex.errorCode()).isEqualTo(AuthErrorCode.PAYMENT_PASSWORD_ALREADY_SET));
        verify(passwords, never()).save(any());
    }

    @Test
    void changesPasswordAfterVerifyingOldOne() {
        PaymentPassword row = PaymentPassword.create(userId, "$2a$10$old");
        when(passwords.findByIdForUpdate(userId)).thenReturn(Optional.of(row));
        when(hasher.matches("123456", "$2a$10$old")).thenReturn(true);
        when(hasher.hash("654321")).thenReturn("$2a$10$new");

        service.change(userId, new PaymentPasswordApi.ChangeCommand("123456", "654321"));

        assertThat(row.getPasswordHash()).isEqualTo("$2a$10$new");
        verify(passwords).save(row);
    }

    @Test
    void rejectsWrongOldPasswordWhenChanging() {
        PaymentPassword row = PaymentPassword.create(userId, "$2a$10$old");
        when(passwords.findByIdForUpdate(userId)).thenReturn(Optional.of(row));
        when(hasher.matches("000000", "$2a$10$old")).thenReturn(false);

        assertThatThrownBy(() -> service.change(userId,
                new PaymentPasswordApi.ChangeCommand("000000", "654321")))
                .isInstanceOfSatisfying(BizException.class,
                        ex -> assertThat(ex.errorCode()).isEqualTo(AuthErrorCode.INVALID_PAYMENT_PASSWORD));
        assertThat(row.getFailedAttempts()).isEqualTo(1);
    }

    @Test
    void verifyRejectsWhenPasswordNotSet() {
        when(passwords.findByIdForUpdate(userId)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.verify(userId, "123456"))
                .isInstanceOfSatisfying(BizException.class,
                        ex -> assertThat(ex.errorCode()).isEqualTo(AuthErrorCode.PAYMENT_PASSWORD_NOT_SET));
    }

    @Test
    void verifyRejectsMalformedPassword() {
        assertThatThrownBy(() -> service.verify(userId, "12345"))
                .isInstanceOfSatisfying(BizException.class,
                        ex -> assertThat(ex.errorCode()).isEqualTo(AuthErrorCode.INVALID_PAYMENT_PASSWORD));
        verify(passwords, never()).findByIdForUpdate(any());
    }

    @Test
    void verifyAcceptsCorrectPasswordAndClearsFailures() {
        PaymentPassword row = PaymentPassword.create(userId, "$2a$10$pin");
        when(passwords.findByIdForUpdate(userId)).thenReturn(Optional.of(row));
        when(hasher.matches("123456", "$2a$10$pin")).thenReturn(true);

        service.verify(userId, "123456");

        assertThat(row.getFailedAttempts()).isZero();
        verify(passwords).save(row);
    }

    @Test
    void fiveWrongAttemptsLockThePaymentPassword() {
        PaymentPassword row = PaymentPassword.create(userId, "$2a$10$pin");
        when(passwords.findByIdForUpdate(userId)).thenReturn(Optional.of(row));
        when(hasher.matches(any(), any())).thenReturn(false);
        when(passwords.save(any(PaymentPassword.class))).thenAnswer(inv -> inv.getArgument(0));

        for (int attempt = 1; attempt <= PaymentPassword.MAX_FAILED_ATTEMPTS; attempt++) {
            assertThatThrownBy(() -> service.verify(userId, "000000"))
                    .isInstanceOf(BizException.class);
        }

        assertThat(row.isLocked(Instant.now())).isTrue();

        assertThatThrownBy(() -> service.verify(userId, "123456"))
                .isInstanceOfSatisfying(BizException.class,
                        ex -> assertThat(ex.errorCode()).isEqualTo(AuthErrorCode.PAYMENT_PASSWORD_LOCKED));
    }

    @Test
    void statusReportsWhetherPasswordIsSet() {
        when(passwords.findById(userId)).thenReturn(Optional.empty());
        assertThat(service.status(userId).set()).isFalse();

        when(passwords.findById(userId))
                .thenReturn(Optional.of(PaymentPassword.create(userId, "$2a$10$pin")));
        assertThat(service.status(userId).set()).isTrue();
    }
}
