package com.tidemall.common.core;

import org.junit.jupiter.api.Test;

import java.math.BigInteger;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class MoneyTest {

    @Test
    void convertsMinorUnitsToTokenUnitsUsingTokenDecimals() {
        // 12.90 USDT, BSC USDT has 18 decimals
        assertThat(Money.usdt(12_900_000).toChainAmount(18))
                .isEqualTo(new BigInteger("12900000000000000000"));
    }

    @Test
    void rejectsPrecisionLossWhenConvertingBack() {
        assertThat(Money.fromChainAmount(new BigInteger("12900000000000000000"), 18)).isEqualTo(12_900_000);
        assertThatThrownBy(() -> Money.fromChainAmount(BigInteger.ONE, 18))
                .isInstanceOf(ArithmeticException.class);
    }

    @Test
    void commissionMatchesOnChainRounding() {
        assertThat(Money.commission(10_000_000, 500)).isEqualTo(500_000);
        assertThat(Money.commission(3, 500)).isZero();
        assertThatThrownBy(() -> Money.commission(1, 10_001)).isInstanceOf(IllegalArgumentException.class);
        // 平台业务上限 1000 bps 由 merchant 模块校验，Money 只保证不超过 100%
        assertThat(Money.commission(100, 1_000)).isEqualTo(10);
    }

    @Test
    void rejectsNegativeAmounts() {
        assertThatThrownBy(() -> Money.usdt(-1)).isInstanceOf(IllegalArgumentException.class);
    }
}
