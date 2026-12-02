package com.tidemall.app.merchant.web;

import java.time.Instant;
import java.time.format.DateTimeFormatter;
import java.util.UUID;

/**
 * Canonical EIP-191 payload a merchant owner signs before the payout address
 * can be rotated.
 *
 * <p>Every field that scopes the authorisation is included: the application
 * domain (anti cross-app replay), the chain (anti cross-chain replay), the
 * merchant, the currently bound address (proves the change starts from the
 * address the owner knows) and the new address. {@code issuedAt} bounds the
 * signature lifetime.</p>
 */
public final class PayoutAddressChangeMessage {

    public static final String DOMAIN = "tidemall.merchant.payout-address";

    private PayoutAddressChangeMessage() {
    }

    public static String build(long chainId, UUID merchantId, String oldAddress, String newAddress,
                               Instant issuedAt) {
        return "TideMall payout address change\n"
                + "domain: " + DOMAIN + "\n"
                + "chainId: " + chainId + "\n"
                + "merchantId: " + merchantId + "\n"
                + "oldAddress: " + oldAddress + "\n"
                + "newAddress: " + newAddress + "\n"
                + "issuedAt: " + DateTimeFormatter.ISO_INSTANT.format(issuedAt);
    }
}
