package com.tidemall.identity.domain;

import java.time.Instant;

/**
 * Human readable EIP-191 message. Keep the exact layout: the client signs this string verbatim.
 */
public final class LoginMessage {

    private LoginMessage() {
    }

    public static String build(String address, String nonce, long chainId, String domain,
                               Instant issuedAt, Instant expiration) {
        return "tidemall.app wants you to sign in with your wallet:\n"
                + address + "\n\n"
                + "Nonce: " + nonce + "\n"
                + "Chain ID: " + chainId + "\n"
                + "Issued At: " + issuedAt + "\n"
                + "Expiration Time: " + expiration + "\n"
                + "Domain: " + domain + "\n"
                + "Statement: Sign in to TideMall. This request will not trigger a blockchain transaction or cost any gas.";
    }
}
