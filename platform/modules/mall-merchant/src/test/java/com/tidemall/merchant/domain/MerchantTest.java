package com.tidemall.merchant.domain;

import com.tidemall.common.core.BizException;
import com.tidemall.merchant.api.MerchantErrorCode;
import org.junit.jupiter.api.Test;

import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class MerchantTest {

    private static final String WALLET = "0x0000000000000000000000000000000000000001";

    @Test
    void newApplicationStartsPending() {
        Merchant merchant = apply();

        assertThat(merchant.getStatus()).isEqualTo(MerchantStatus.PENDING);
        assertThat(merchant.getCommissionBps()).isEqualTo(500);
        assertThat(merchant.getPayoutAddress()).isEqualTo(WALLET);
    }

    @Test
    void approveRequiresPendingStatus() {
        Merchant merchant = apply();
        UUID reviewer = UUID.randomUUID();

        merchant.approve(reviewer);

        assertThat(merchant.getStatus()).isEqualTo(MerchantStatus.ACTIVE);
        assertThat(merchant.getReviewedBy()).isEqualTo(reviewer);
        assertThatThrownBy(() -> merchant.approve(reviewer))
                .isInstanceOf(BizException.class)
                .extracting(ex -> ((BizException) ex).errorCode())
                .isEqualTo(MerchantErrorCode.MERCHANT_STATUS_INVALID);
    }

    @Test
    void rejectedApplicationCanBeResubmitted() {
        Merchant merchant = apply();
        UUID reviewer = UUID.randomUUID();
        merchant.reject(reviewer, "missing kyc");

        merchant.reapply("Tide Shop 2", "tide-shop-2", MerchantType.COMPANY, WALLET,
                "Alice", "10086", Map.of("license", "x"));

        assertThat(merchant.getStatus()).isEqualTo(MerchantStatus.PENDING);
        assertThat(merchant.getSlug()).isEqualTo("tide-shop-2");
        assertThat(merchant.getReviewNote()).isNull();
        assertThat(merchant.getReviewedBy()).isNull();
    }

    @Test
    void suspendAndResume() {
        Merchant merchant = apply();
        UUID reviewer = UUID.randomUUID();
        merchant.approve(reviewer);

        merchant.suspend(reviewer, "fraud");
        assertThat(merchant.getStatus()).isEqualTo(MerchantStatus.SUSPENDED);

        merchant.resume(reviewer);
        assertThat(merchant.getStatus()).isEqualTo(MerchantStatus.ACTIVE);
        assertThat(merchant.getReviewNote()).isNull();
    }

    @Test
    void changePayoutAddressRequiresActiveStatus() {
        Merchant merchant = apply();

        assertThatThrownBy(() -> merchant.changePayoutAddress(newWallet()))
                .isInstanceOf(BizException.class)
                .extracting(ex -> ((BizException) ex).errorCode())
                .isEqualTo(MerchantErrorCode.MERCHANT_INACTIVE);

        Merchant suspended = active();
        suspended.suspend(UUID.randomUUID(), "review");
        assertThatThrownBy(() -> suspended.changePayoutAddress(newWallet()))
                .isInstanceOf(BizException.class)
                .extracting(ex -> ((BizException) ex).errorCode())
                .isEqualTo(MerchantErrorCode.MERCHANT_INACTIVE);
    }

    @Test
    void changePayoutAddressStoresLowercaseAddress() {
        Merchant merchant = active();

        merchant.changePayoutAddress(newWallet().toUpperCase());

        assertThat(merchant.getPayoutAddress()).isEqualTo(newWallet());
    }

    @Test
    void changePayoutAddressRejectsInvalidFormat() {
        Merchant merchant = active();

        assertThatThrownBy(() -> merchant.changePayoutAddress("0x1234"))
                .isInstanceOf(BizException.class)
                .extracting(ex -> ((BizException) ex).errorCode())
                .isEqualTo(MerchantErrorCode.MERCHANT_PAYOUT_ADDRESS_INVALID);
        assertThatThrownBy(() -> merchant.changePayoutAddress(newWallet().replace("0x", "")))
                .isInstanceOf(BizException.class)
                .extracting(ex -> ((BizException) ex).errorCode())
                .isEqualTo(MerchantErrorCode.MERCHANT_PAYOUT_ADDRESS_INVALID);
    }

    @Test
    void changePayoutAddressRejectsUnchangedAddress() {
        Merchant merchant = active();

        assertThatThrownBy(() -> merchant.changePayoutAddress(WALLET))
                .isInstanceOf(BizException.class)
                .extracting(ex -> ((BizException) ex).errorCode())
                .isEqualTo(com.tidemall.common.core.CommonErrorCode.VALIDATION_FAILED);
    }

    private static Merchant active() {
        Merchant merchant = apply();
        merchant.approve(UUID.randomUUID());
        return merchant;
    }

    private static String newWallet() {
        return "0x00000000000000000000000000000000000000ff";
    }

    private static Merchant apply() {
        return Merchant.apply(UUID.randomUUID(), "Tide Shop", "tide-shop", MerchantType.INDIVIDUAL,
                WALLET, "Alice", "10086", Map.of());
    }
}
