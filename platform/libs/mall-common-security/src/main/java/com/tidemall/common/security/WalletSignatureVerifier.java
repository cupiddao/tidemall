package com.tidemall.common.security;

import com.tidemall.common.core.BizException;
import org.web3j.crypto.Keys;
import org.web3j.crypto.Sign;
import org.web3j.utils.Numeric;

import java.math.BigInteger;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;

/**
 * Recovers the signer of an EIP-191 personal_sign message (EOA only).
 * Smart-wallet (EIP-1271) verification is delegated to an on-chain call in the identity module.
 */
public class WalletSignatureVerifier {

    private static final int SIGNATURE_BYTES = 65;

    public String recoverAddress(String message, String signatureHex) {
        byte[] signature = decode(signatureHex);
        byte[] r = Arrays.copyOfRange(signature, 0, 32);
        byte[] s = Arrays.copyOfRange(signature, 32, 64);
        byte v = signature[64];
        if (v < 27) {
            v = (byte) (v + 27);
        }
        try {
            BigInteger publicKey = Sign.signedPrefixedMessageToKey(
                    message.getBytes(StandardCharsets.UTF_8), new Sign.SignatureData(v, r, s));
            return "0x" + Keys.getAddress(publicKey);
        } catch (Exception ex) {
            throw new BizException(SecurityErrorCode.INVALID_SIGNATURE, "signature verification failed");
        }
    }

    private byte[] decode(String signatureHex) {
        if (signatureHex == null || signatureHex.isBlank()) {
            throw new BizException(SecurityErrorCode.INVALID_SIGNATURE, "signature is required");
        }
        String hex = signatureHex.startsWith("0x") ? signatureHex.substring(2) : signatureHex;
        if (hex.length() != SIGNATURE_BYTES * 2) {
            throw new BizException(SecurityErrorCode.INVALID_SIGNATURE, "signature must be 65 bytes");
        }
        return Numeric.hexStringToByteArray(hex);
    }
}
