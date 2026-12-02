package com.tidemall.merchant.domain;

import com.tidemall.common.core.BizException;
import com.tidemall.merchant.api.MerchantErrorCode;

import java.util.Locale;
import java.util.regex.Pattern;

/**
 * Payout wallet address value object.
 *
 * <p>Invariant: always stored as a lowercase 0x-prefixed 20-byte hex string.
 * Mirrors the validation used when a merchant applies, so a change can never
 * introduce an address format the onboarding flow would have rejected.</p>
 */
public record PayoutAddress(String value) {

    private static final Pattern PATTERN = Pattern.compile("^0x[0-9a-f]{40}$");

    public PayoutAddress {
        if (value == null || !PATTERN.matcher(value).matches()) {
            throw new BizException(MerchantErrorCode.MERCHANT_PAYOUT_ADDRESS_INVALID,
                    "invalid payout wallet address");
        }
    }

    public static PayoutAddress of(String raw) {
        if (raw == null || raw.isBlank()) {
            throw new BizException(MerchantErrorCode.MERCHANT_PAYOUT_ADDRESS_INVALID,
                    "payoutAddress is required");
        }
        return new PayoutAddress(raw.trim().toLowerCase(Locale.ROOT));
    }
}
