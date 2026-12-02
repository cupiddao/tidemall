package com.tidemall.common.security;

import com.tidemall.common.core.BizException;
import org.junit.jupiter.api.Test;
import org.web3j.crypto.ECKeyPair;
import org.web3j.crypto.Keys;
import org.web3j.crypto.Sign;
import org.web3j.utils.Numeric;

import java.nio.charset.StandardCharsets;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class WalletSignatureVerifierTest {

    private final WalletSignatureVerifier verifier = new WalletSignatureVerifier();

    @Test
    void recoversTheSignerOfAPersonalSignMessage() throws Exception {
        ECKeyPair keyPair = Keys.createEcKeyPair();
        String expectedAddress = "0x" + Keys.getAddress(keyPair);
        String message = "tidemall.app wants you to sign in with your wallet:\n0xabc\n\nNonce: 1234";

        Sign.SignatureData signature = Sign.signPrefixedMessage(
                message.getBytes(StandardCharsets.UTF_8), keyPair);

        assertThat(verifier.recoverAddress(message, toHex(signature)))
                .isEqualToIgnoringCase(expectedAddress);
    }

    @Test
    void rejectsMessageThatWasNotTheSignedOne() throws Exception {
        ECKeyPair keyPair = Keys.createEcKeyPair();
        Sign.SignatureData signature = Sign.signPrefixedMessage(
                "original".getBytes(StandardCharsets.UTF_8), keyPair);

        String recovered = verifier.recoverAddress("tampered", toHex(signature));

        assertThat(recovered).isNotEqualToIgnoringCase("0x" + Keys.getAddress(keyPair));
    }

    @Test
    void rejectsMalformedSignature() {
        assertThatThrownBy(() -> verifier.recoverAddress("msg", "0x1234"))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("65 bytes");
    }

    private String toHex(Sign.SignatureData signature) {
        byte[] bytes = new byte[65];
        System.arraycopy(signature.getR(), 0, bytes, 0, 32);
        System.arraycopy(signature.getS(), 0, bytes, 32, 32);
        bytes[64] = signature.getV()[0];
        return Numeric.toHexString(bytes);
    }
}
