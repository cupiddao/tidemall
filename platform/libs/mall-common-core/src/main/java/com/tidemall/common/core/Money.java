package com.tidemall.common.core;

import java.math.BigInteger;

/**
 * USDT amounts are stored in minor units (6 decimals). Never use floating point for money.
 */
public record Money(long minor, String currency) {

    public static final String USDT = "USDT";
    public static final int MINOR_SCALE = 6;
    private static final int MAX_FEE_BPS = 10_000;

    public Money {
        if (minor < 0) {
            throw new IllegalArgumentException("minor must be >= 0");
        }
        if (currency == null || currency.isBlank()) {
            throw new IllegalArgumentException("currency is required");
        }
    }

    public static Money usdt(long minor) {
        return new Money(minor, USDT);
    }

    /** 6-decimals business amount -> token smallest unit (BSC USDT uses 18 decimals). */
    public BigInteger toChainAmount(int tokenDecimals) {
        if (tokenDecimals < MINOR_SCALE) {
            throw new IllegalArgumentException("token decimals must be >= " + MINOR_SCALE);
        }
        return BigInteger.valueOf(minor).multiply(BigInteger.TEN.pow(tokenDecimals - MINOR_SCALE));
    }

    public static long fromChainAmount(BigInteger chainAmount, int tokenDecimals) {
        if (tokenDecimals < MINOR_SCALE) {
            throw new IllegalArgumentException("token decimals must be >= " + MINOR_SCALE);
        }
        BigInteger[] qr = chainAmount.divideAndRemainder(BigInteger.TEN.pow(tokenDecimals - MINOR_SCALE));
        if (qr[1].signum() != 0) {
            throw new ArithmeticException("chain amount has more precision than " + MINOR_SCALE + " decimals");
        }
        return qr[0].longValueExact();
    }

    /** Mirrors the on-chain formula: fee = amount * feeBps / 10_000, rounded down. */
    public static long commission(long amountMinor, int feeBps) {
        if (feeBps < 0 || feeBps > MAX_FEE_BPS) {
            throw new IllegalArgumentException("feeBps out of range: " + feeBps);
        }
        return Math.multiplyExact(amountMinor, (long) feeBps) / MAX_FEE_BPS;
    }

    public Money plus(Money other) {
        requireSameCurrency(other);
        return new Money(Math.addExact(minor, other.minor), currency);
    }

    public Money minus(Money other) {
        requireSameCurrency(other);
        return new Money(Math.subtractExact(minor, other.minor), currency);
    }

    private void requireSameCurrency(Money other) {
        if (!currency.equals(other.currency)) {
            throw new IllegalArgumentException("currency mismatch: " + currency + " vs " + other.currency);
        }
    }
}
