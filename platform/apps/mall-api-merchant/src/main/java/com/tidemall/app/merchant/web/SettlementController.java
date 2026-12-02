package com.tidemall.app.merchant.web;

import com.tidemall.common.core.PageResult;
import com.tidemall.common.web.ApiResponse;
import com.tidemall.settlement.api.SettlementApi;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

@RestController
@RequestMapping("/api/merchant/v1")
public class SettlementController {

    private final SettlementApi settlementApi;
    private final MerchantScope merchantScope;

    public SettlementController(SettlementApi settlementApi, MerchantScope merchantScope) {
        this.settlementApi = settlementApi;
        this.merchantScope = merchantScope;
    }

    @GetMapping("/settlements")
    public ApiResponse<SettlementApi.BalanceView> balance(
            @RequestHeader(name = "X-Merchant-Id", required = false) String merchantIdHeader) {
        return ApiResponse.ok(settlementApi.balance(merchantScope.require(merchantIdHeader)));
    }

    @GetMapping("/settlements/entries")
    public ApiResponse<PageResult<SettlementApi.LedgerEntryView>> entries(
            @RequestHeader(name = "X-Merchant-Id", required = false) String merchantIdHeader,
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "20") int size) {
        UUID merchantId = merchantScope.require(merchantIdHeader);
        return ApiResponse.ok(settlementApi.entries(merchantId, page, size));
    }

    @GetMapping("/payouts")
    public ApiResponse<PageResult<SettlementApi.PayoutView>> payouts(
            @RequestHeader(name = "X-Merchant-Id", required = false) String merchantIdHeader,
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "20") int size) {
        UUID merchantId = merchantScope.require(merchantIdHeader);
        return ApiResponse.ok(settlementApi.payouts(merchantId, page, size));
    }

    @PostMapping("/payouts")
    public ApiResponse<SettlementApi.PayoutView> requestPayout(
            @RequestHeader(name = "X-Merchant-Id", required = false) String merchantIdHeader,
            @Valid @RequestBody PayoutRequest request) {
        UUID merchantId = merchantScope.require(merchantIdHeader);
        return ApiResponse.ok(settlementApi.requestPayout(merchantId, request.amountMinor()));
    }

    @PostMapping("/payouts/{payoutNo}:submitted")
    public ApiResponse<SettlementApi.PayoutView> submitPayout(
            @RequestHeader(name = "X-Merchant-Id", required = false) String merchantIdHeader,
            @PathVariable String payoutNo,
            @Valid @RequestBody SubmitRequest request) {
        UUID merchantId = merchantScope.require(merchantIdHeader);
        return ApiResponse.ok(settlementApi.submitPayout(merchantId, payoutNo, request.txHash()));
    }

    public record PayoutRequest(@Min(1) long amountMinor) {
    }

    public record SubmitRequest(@NotBlank @Size(max = 80) String txHash) {
    }
}
