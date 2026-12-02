package com.tidemall.app.merchant.web;

import com.tidemall.common.core.BizException;
import com.tidemall.common.core.PageResult;
import com.tidemall.common.security.WalletSignatureVerifier;
import com.tidemall.identity.api.AuthApi;
import com.tidemall.identity.api.UserApi;
import com.tidemall.merchant.api.MerchantApi;
import com.tidemall.merchant.api.MerchantErrorCode;
import com.tidemall.payment.api.PaymentApi;
import com.tidemall.payment.api.PaymentErrorCode;
import com.tidemall.settlement.api.SettlementApi;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.web3j.crypto.Credentials;
import org.web3j.crypto.Sign;
import org.web3j.utils.Numeric;

import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class PayoutAddressChangeServiceTest {

    private static final UUID MERCHANT_ID = UUID.randomUUID();
    private static final UUID OWNER_ID = UUID.randomUUID();
    private static final UUID OUTSIDER_ID = UUID.randomUUID();
    private static final String OLD_ADDRESS = "0x0000000000000000000000000000000000000001";
    private static final String NEW_ADDRESS = "0x0000000000000000000000000000000000000002";
    private static final String OTHER_ADDRESS = "0x0000000000000000000000000000000000000003";
    private static final long CHAIN_ID = 97L;
    private static final Instant NOW = Instant.parse("2026-11-03T12:00:00Z");

    private final Credentials ownerWallet = Credentials.create("0x" + "11".repeat(32));
    private final Credentials attackerWallet = Credentials.create("0x" + "22".repeat(32));

    @Mock
    private MerchantApi merchantApi;

    @Mock
    private UserApi userApi;

    @Mock
    private SettlementApi settlementApi;

    @Mock
    private PaymentApi paymentApi;

    private PayoutAddressChangeService service;

    @BeforeEach
    void setUp() {
        service = new PayoutAddressChangeService(merchantApi, userApi, settlementApi, paymentApi,
                new WalletSignatureVerifier(), CHAIN_ID, Clock.fixed(NOW, ZoneOffset.UTC));
    }

    @Test
    void rotatesAddressWhenOwnerSignatureAndChecksPass() {
        stubOwnedMerchantWithWallet();
        stubNoPayouts();
        when(merchantApi.updatePayoutAddress(MERCHANT_ID, NEW_ADDRESS, OWNER_ID))
                .thenReturn(view(OWNER_ID, NEW_ADDRESS));

        MerchantApi.MerchantView result = service.change(OWNER_ID, NEW_ADDRESS, CHAIN_ID, NOW,
                sign(ownerWallet, message(NEW_ADDRESS, NOW)));

        assertThat(result.payoutAddress()).isEqualTo(NEW_ADDRESS);
        verify(paymentApi).requireCommissionChangeAllowed(MERCHANT_ID, OLD_ADDRESS);
    }

    @Test
    void rejectsSignatureFromAnotherWallet() {
        stubOwnedMerchantWithWallet();

        assertThatThrownBy(() -> service.change(OWNER_ID, NEW_ADDRESS, CHAIN_ID, NOW,
                sign(attackerWallet, message(NEW_ADDRESS, NOW))))
                .isInstanceOf(BizException.class)
                .extracting(ex -> ((BizException) ex).errorCode())
                .isEqualTo(MerchantErrorCode.MERCHANT_PAYOUT_SIGNATURE_INVALID);
        verifyNoInteractions(settlementApi, paymentApi);
        verify(merchantApi, never()).updatePayoutAddress(MERCHANT_ID, NEW_ADDRESS, OWNER_ID);
    }

    @Test
    void rejectsSignatureBoundToAnotherNewAddress() {
        stubOwnedMerchantWithWallet();

        assertThatThrownBy(() -> service.change(OWNER_ID, OTHER_ADDRESS, CHAIN_ID, NOW,
                sign(ownerWallet, message(NEW_ADDRESS, NOW))))
                .isInstanceOf(BizException.class)
                .extracting(ex -> ((BizException) ex).errorCode())
                .isEqualTo(MerchantErrorCode.MERCHANT_PAYOUT_SIGNATURE_INVALID);
    }

    @Test
    void rejectsTamperedSignature() {
        stubOwnedMerchantWithWallet();
        String valid = sign(ownerWallet, message(NEW_ADDRESS, NOW));
        String tampered = "0x" + (valid.charAt(2) == '0' ? "1" : "0") + valid.substring(3);

        assertThatThrownBy(() -> service.change(OWNER_ID, NEW_ADDRESS, CHAIN_ID, NOW, tampered))
                .isInstanceOf(BizException.class)
                .extracting(ex -> ((BizException) ex).errorCode())
                .isEqualTo(MerchantErrorCode.MERCHANT_PAYOUT_SIGNATURE_INVALID);
    }

    @Test
    void rejectsExpiredIssuedAt() {
        stubOwnedMerchant();
        Instant issuedAt = NOW.minusSeconds(301);

        assertThatThrownBy(() -> service.change(OWNER_ID, NEW_ADDRESS, CHAIN_ID, issuedAt,
                sign(ownerWallet, message(NEW_ADDRESS, issuedAt))))
                .isInstanceOf(BizException.class)
                .extracting(ex -> ((BizException) ex).errorCode())
                .isEqualTo(MerchantErrorCode.MERCHANT_PAYOUT_SIGNATURE_EXPIRED);
    }

    @Test
    void rejectsIssuedAtTooFarInTheFuture() {
        stubOwnedMerchant();
        Instant issuedAt = NOW.plusSeconds(301);

        assertThatThrownBy(() -> service.change(OWNER_ID, NEW_ADDRESS, CHAIN_ID, issuedAt,
                sign(ownerWallet, message(NEW_ADDRESS, issuedAt))))
                .isInstanceOf(BizException.class)
                .extracting(ex -> ((BizException) ex).errorCode())
                .isEqualTo(MerchantErrorCode.MERCHANT_PAYOUT_SIGNATURE_EXPIRED);
    }

    @Test
    void rejectsUnexpectedChainId() {
        stubOwnedMerchant();

        assertThatThrownBy(() -> service.change(OWNER_ID, NEW_ADDRESS, 98L, NOW,
                sign(ownerWallet, message(NEW_ADDRESS, NOW))))
                .isInstanceOf(BizException.class)
                .extracting(ex -> ((BizException) ex).errorCode())
                .isEqualTo(MerchantErrorCode.MERCHANT_PAYOUT_SIGNATURE_INVALID);
    }

    @Test
    void rejectsRequestedPayout() {
        stubOwnedMerchantWithWallet();
        when(settlementApi.searchPayouts(MERCHANT_ID, "REQUESTED", 1, 1))
                .thenReturn(new PageResult<>(List.of(), 1, 1, 1));

        assertThatThrownBy(() -> service.change(OWNER_ID, NEW_ADDRESS, CHAIN_ID, NOW,
                sign(ownerWallet, message(NEW_ADDRESS, NOW))))
                .isInstanceOf(BizException.class)
                .extracting(ex -> ((BizException) ex).errorCode())
                .isEqualTo(MerchantErrorCode.MERCHANT_PAYOUT_CHANGE_BLOCKED);
        verifyNoInteractions(paymentApi);
        verify(merchantApi, never()).updatePayoutAddress(MERCHANT_ID, NEW_ADDRESS, OWNER_ID);
    }

    @Test
    void rejectsSubmittedPayout() {
        stubOwnedMerchantWithWallet();
        when(settlementApi.searchPayouts(MERCHANT_ID, "REQUESTED", 1, 1)).thenReturn(emptyPage());
        when(settlementApi.searchPayouts(MERCHANT_ID, "SUBMITTED", 1, 1))
                .thenReturn(new PageResult<>(List.of(), 1, 1, 1));

        assertThatThrownBy(() -> service.change(OWNER_ID, NEW_ADDRESS, CHAIN_ID, NOW,
                sign(ownerWallet, message(NEW_ADDRESS, NOW))))
                .isInstanceOf(BizException.class)
                .extracting(ex -> ((BizException) ex).errorCode())
                .isEqualTo(MerchantErrorCode.MERCHANT_PAYOUT_CHANGE_BLOCKED);
        verifyNoInteractions(paymentApi);
    }

    @Test
    void rejectsOpenPaymentIntentAndRewritesToConflict() {
        stubOwnedMerchantWithWallet();
        stubNoPayouts();
        org.mockito.Mockito.doThrow(new BizException(PaymentErrorCode.PAYMENT_RATE_CHANGE_BLOCKED,
                        "merchant has an open payment intent"))
                .when(paymentApi).requireCommissionChangeAllowed(MERCHANT_ID, OLD_ADDRESS);

        assertThatThrownBy(() -> service.change(OWNER_ID, NEW_ADDRESS, CHAIN_ID, NOW,
                sign(ownerWallet, message(NEW_ADDRESS, NOW))))
                .isInstanceOf(BizException.class)
                .satisfies(ex -> {
                    BizException biz = (BizException) ex;
                    assertThat(biz.errorCode()).isEqualTo(MerchantErrorCode.MERCHANT_PAYOUT_CHANGE_BLOCKED);
                    assertThat(biz.errorCode().httpStatus()).isEqualTo(409);
                });
        verify(merchantApi, never()).updatePayoutAddress(MERCHANT_ID, NEW_ADDRESS, OWNER_ID);
    }

    @Test
    void rejectsMalformedAddressBeforeCallingDownstream() {
        stubOwnedMerchant();

        assertThatThrownBy(() -> service.change(OWNER_ID, "0x1234", CHAIN_ID, NOW, "0x00"))
                .isInstanceOf(BizException.class)
                .extracting(ex -> ((BizException) ex).errorCode())
                .isEqualTo(MerchantErrorCode.MERCHANT_PAYOUT_ADDRESS_INVALID);
        verifyNoInteractions(userApi, settlementApi, paymentApi);
    }

    @Test
    void rejectsUserWhoIsNotTheMerchantOwner() {
        when(merchantApi.findByOwner(OUTSIDER_ID)).thenReturn(Optional.of(view(OWNER_ID, OLD_ADDRESS)));

        assertThatThrownBy(() -> service.change(OUTSIDER_ID, NEW_ADDRESS, CHAIN_ID, NOW, "0x00"))
                .isInstanceOf(BizException.class)
                .extracting(ex -> ((BizException) ex).errorCode())
                .isEqualTo(MerchantErrorCode.MERCHANT_SCOPE_DENIED);
    }

    @Test
    void rejectsUserWithoutMerchant() {
        when(merchantApi.findByOwner(OWNER_ID)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.change(OWNER_ID, NEW_ADDRESS, CHAIN_ID, NOW, "0x00"))
                .isInstanceOf(BizException.class)
                .extracting(ex -> ((BizException) ex).errorCode())
                .isEqualTo(MerchantErrorCode.MERCHANT_NOT_FOUND);
    }

    @Test
    void historyIsScopedToTheOwnedMerchant() {
        stubOwnedMerchant();
        PageResult<MerchantApi.PayoutAddressChangeView> page =
                new PageResult<>(List.of(), 1, 20, 0);
        when(merchantApi.payoutAddressChanges(MERCHANT_ID, 1, 20)).thenReturn(page);

        assertThat(service.history(OWNER_ID, 1, 20)).isSameAs(page);
    }

    @Test
    void signedMessageBindsEveryAuthorizationField() {
        String message = message(NEW_ADDRESS, NOW);

        assertThat(message)
                .contains("domain: " + PayoutAddressChangeMessage.DOMAIN)
                .contains("chainId: " + CHAIN_ID)
                .contains("merchantId: " + MERCHANT_ID)
                .contains("oldAddress: " + OLD_ADDRESS)
                .contains("newAddress: " + NEW_ADDRESS)
                .contains("issuedAt: " + NOW);
    }

    private void stubOwnedMerchant() {
        when(merchantApi.findByOwner(OWNER_ID)).thenReturn(Optional.of(view(OWNER_ID, OLD_ADDRESS)));
    }

    private void stubOwnedMerchantWithWallet() {
        stubOwnedMerchant();
        when(userApi.get(OWNER_ID)).thenReturn(new AuthApi.UserView(OWNER_ID,
                ownerWallet.getAddress().toLowerCase(), "owner", null, List.of("MERCHANT_OWNER")));
    }

    private void stubNoPayouts() {
        when(settlementApi.searchPayouts(MERCHANT_ID, "REQUESTED", 1, 1)).thenReturn(emptyPage());
        when(settlementApi.searchPayouts(MERCHANT_ID, "SUBMITTED", 1, 1)).thenReturn(emptyPage());
    }

    private static PageResult<SettlementApi.PayoutView> emptyPage() {
        return new PageResult<>(List.of(), 1, 1, 0);
    }

    private static MerchantApi.MerchantView view(UUID ownerId, String payoutAddress) {
        return new MerchantApi.MerchantView(MERCHANT_ID, ownerId, "Tide Shop", "tide-shop",
                "INDIVIDUAL", "ACTIVE", 500, payoutAddress, null, null, null, NOW, NOW);
    }

    private static String message(String newAddress, Instant issuedAt) {
        return PayoutAddressChangeMessage.build(CHAIN_ID, MERCHANT_ID, OLD_ADDRESS, newAddress, issuedAt);
    }

    private static String sign(Credentials credentials, String message) {
        Sign.SignatureData data = Sign.signPrefixedMessage(
                message.getBytes(StandardCharsets.UTF_8), credentials.getEcKeyPair());
        byte[] signature = new byte[65];
        System.arraycopy(data.getR(), 0, signature, 0, 32);
        System.arraycopy(data.getS(), 0, signature, 32, 32);
        signature[64] = data.getV()[0];
        return Numeric.toHexString(signature);
    }
}
