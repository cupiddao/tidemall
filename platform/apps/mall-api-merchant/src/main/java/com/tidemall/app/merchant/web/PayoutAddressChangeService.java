package com.tidemall.app.merchant.web;

import com.tidemall.common.core.BizException;
import com.tidemall.common.core.CommonErrorCode;
import com.tidemall.common.core.PageResult;
import com.tidemall.common.security.WalletSignatureVerifier;
import com.tidemall.identity.api.UserApi;
import com.tidemall.merchant.api.MerchantApi;
import com.tidemall.merchant.api.MerchantErrorCode;
import com.tidemall.payment.api.PaymentApi;
import com.tidemall.settlement.api.SettlementApi;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import java.util.regex.Pattern;

/**
 * Merchant BFF orchestration for payout address rotation.
 *
 * <p>The merchant domain module intentionally does not know about payment or
 * settlement. This BFF is the only place that combines:</p>
 * <ol>
 *     <li>owner-only scope resolution,</li>
 *     <li>EIP-191 signature verification against the owner wallet,</li>
 *     <li>the settlement check (no REQUESTED/SUBMITTED payout),</li>
 *     <li>the payment check (no unfinished order / open payment intent),</li>
 *     <li>the actual merchant domain transition.</li>
 * </ol>
 */
@Service
public class PayoutAddressChangeService {

    private static final Duration MAX_CLOCK_SKEW = Duration.ofMinutes(5);
    private static final Pattern LOWER_ADDRESS = Pattern.compile("^0x[0-9a-f]{40}$");

    private final MerchantApi merchantApi;
    private final UserApi userApi;
    private final SettlementApi settlementApi;
    private final PaymentApi paymentApi;
    private final WalletSignatureVerifier signatureVerifier;
    private final long expectedChainId;
    private final Clock clock;

    @Autowired
    public PayoutAddressChangeService(MerchantApi merchantApi,
                                      UserApi userApi,
                                      SettlementApi settlementApi,
                                      PaymentApi paymentApi,
                                      WalletSignatureVerifier signatureVerifier,
                                      @Value("${tidemall.payment.chain-id:97}") long expectedChainId) {
        this(merchantApi, userApi, settlementApi, paymentApi, signatureVerifier, expectedChainId,
                Clock.systemUTC());
    }

    PayoutAddressChangeService(MerchantApi merchantApi,
                               UserApi userApi,
                               SettlementApi settlementApi,
                               PaymentApi paymentApi,
                               WalletSignatureVerifier signatureVerifier,
                               long expectedChainId,
                               Clock clock) {
        this.merchantApi = merchantApi;
        this.userApi = userApi;
        this.settlementApi = settlementApi;
        this.paymentApi = paymentApi;
        this.signatureVerifier = signatureVerifier;
        this.expectedChainId = expectedChainId;
        this.clock = clock;
    }

    public MerchantApi.MerchantView change(UUID actorUserId, String newAddress, Long chainId,
                                           Instant issuedAt, String signature) {
        MerchantApi.MerchantView merchant = requireOwnedMerchant(actorUserId);
        String normalized = normalizeAddress(newAddress);
        if (merchant.payoutAddress().equals(normalized)) {
            throw new BizException(CommonErrorCode.VALIDATION_FAILED,
                    "new payout address must differ from the current address");
        }
        if (chainId == null) {
            throw new BizException(CommonErrorCode.VALIDATION_FAILED, "chainId is required");
        }
        if (chainId != expectedChainId) {
            throw new BizException(MerchantErrorCode.MERCHANT_PAYOUT_SIGNATURE_INVALID,
                    "payout address change must be signed for chainId " + expectedChainId);
        }
        if (issuedAt == null) {
            throw new BizException(CommonErrorCode.VALIDATION_FAILED, "issuedAt is required");
        }
        Duration skew = Duration.between(issuedAt, clock.instant());
        if (skew.abs().compareTo(MAX_CLOCK_SKEW) > 0) {
            throw new BizException(MerchantErrorCode.MERCHANT_PAYOUT_SIGNATURE_EXPIRED,
                    "issuedAt must be within 5 minutes of server time");
        }

        String ownerWallet = userApi.get(merchant.ownerUserId()).wallet();
        String message = PayoutAddressChangeMessage.build(chainId, merchant.id(),
                merchant.payoutAddress(), normalized, issuedAt);
        String signer;
        try {
            signer = signatureVerifier.recoverAddress(message, signature);
        } catch (BizException ex) {
            throw new BizException(MerchantErrorCode.MERCHANT_PAYOUT_SIGNATURE_INVALID,
                    "payout address change signature is invalid");
        }
        if (signer == null || !signer.equalsIgnoreCase(ownerWallet)) {
            throw new BizException(MerchantErrorCode.MERCHANT_PAYOUT_SIGNATURE_INVALID,
                    "signature was not produced by the merchant owner wallet");
        }

        requireNoPendingPayouts(merchant.id());
        requireNoOpenPayments(merchant.id(), merchant.payoutAddress());

        return merchantApi.updatePayoutAddress(merchant.id(), normalized, actorUserId);
    }

    public PageResult<MerchantApi.PayoutAddressChangeView> history(UUID actorUserId, int page, int size) {
        MerchantApi.MerchantView merchant = requireOwnedMerchant(actorUserId);
        return merchantApi.payoutAddressChanges(merchant.id(), page, size);
    }

    private MerchantApi.MerchantView requireOwnedMerchant(UUID actorUserId) {
        MerchantApi.MerchantView merchant = merchantApi.findByOwner(actorUserId)
                .orElseThrow(() -> new BizException(MerchantErrorCode.MERCHANT_NOT_FOUND,
                        "no merchant account found"));
        if (!merchant.ownerUserId().equals(actorUserId)) {
            throw new BizException(MerchantErrorCode.MERCHANT_SCOPE_DENIED,
                    "only the merchant owner can change the payout address");
        }
        return merchant;
    }

    private void requireNoPendingPayouts(UUID merchantId) {
        for (String status : List.of("REQUESTED", "SUBMITTED")) {
            PageResult<SettlementApi.PayoutView> pending =
                    settlementApi.searchPayouts(merchantId, status, 1, 1);
            if (pending.total() > 0) {
                throw new BizException(MerchantErrorCode.MERCHANT_PAYOUT_CHANGE_BLOCKED,
                        "cannot change payout address while a payout is "
                                + status.toLowerCase(Locale.ROOT));
            }
        }
    }

    private void requireNoOpenPayments(UUID merchantId, String currentAddress) {
        try {
            paymentApi.requireCommissionChangeAllowed(merchantId, currentAddress);
        } catch (BizException ex) {
            if (ex.errorCode().httpStatus() == 409) {
                throw new BizException(MerchantErrorCode.MERCHANT_PAYOUT_CHANGE_BLOCKED,
                        "cannot change payout address while the merchant has an unfinished order "
                                + "or an open payment intent; finish or cancel it first");
            }
            throw ex;
        }
    }

    private static String normalizeAddress(String raw) {
        if (raw == null || raw.isBlank()) {
            throw new BizException(MerchantErrorCode.MERCHANT_PAYOUT_ADDRESS_INVALID,
                    "newAddress is required");
        }
        String normalized = raw.trim().toLowerCase(Locale.ROOT);
        if (!LOWER_ADDRESS.matcher(normalized).matches()) {
            throw new BizException(MerchantErrorCode.MERCHANT_PAYOUT_ADDRESS_INVALID,
                    "invalid payout wallet address");
        }
        return normalized;
    }
}
