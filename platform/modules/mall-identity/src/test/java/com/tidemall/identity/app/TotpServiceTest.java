package com.tidemall.identity.app;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class TotpServiceTest {

    private final TotpService totp = new TotpService();

    @Test
    void verifiesCodeForCurrentStepWithWindow() {
        String secret = totp.generateSecret();
        long step = totp.currentStep();
        assertThat(totp.verify(secret, totp.codeAt(secret, step))).isEqualTo(step);
        assertThat(totp.verify(secret, totp.codeAt(secret, step + 1))).isEqualTo(step + 1);
        assertThat(totp.verify(secret, totp.codeAt(secret, step + 10))).isEqualTo(-1);
        assertThat(totp.verify(secret, "000000")).isEqualTo(-1);
    }

    @Test
    void recoveryCodesAreUniqueAndWellFormed() {
        List<String> codes = totp.generateRecoveryCodes(8);
        assertThat(codes).hasSize(8).doesNotHaveDuplicates();
        assertThat(codes).allSatisfy(code -> assertThat(code).matches("[0-9A-F]{5}-[0-9A-F]{5}"));
    }
}
