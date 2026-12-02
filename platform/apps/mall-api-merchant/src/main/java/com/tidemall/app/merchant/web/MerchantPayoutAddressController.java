package com.tidemall.app.merchant.web;

import com.tidemall.common.core.PageResult;
import com.tidemall.common.security.CurrentUser;
import com.tidemall.common.web.ApiResponse;
import com.tidemall.merchant.api.MerchantApi;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.Instant;

@RestController
@RequestMapping("/api/merchant/v1/merchants/mine")
@Tag(name = "Merchant payout address")
public class MerchantPayoutAddressController {

    private final PayoutAddressChangeService payoutAddressChangeService;

    public MerchantPayoutAddressController(PayoutAddressChangeService payoutAddressChangeService) {
        this.payoutAddressChangeService = payoutAddressChangeService;
    }

    @PutMapping("/payout-address")
    @Operation(summary = "Rotate the merchant payout address",
            description = "Requires an EIP-191 signature from the owner wallet over the payout "
                    + "address change message (domain, chainId, merchantId, oldAddress, newAddress, issuedAt).")
    public ApiResponse<MerchantApi.MerchantView> change(@Valid @RequestBody PayoutAddressChangeRequest request) {
        return ApiResponse.ok(payoutAddressChangeService.change(CurrentUser.requireId(),
                request.newAddress(), request.chainId(), request.issuedAt(), request.signature()));
    }

    @GetMapping("/payout-address-changes")
    @Operation(summary = "List payout address change history")
    public ApiResponse<PageResult<MerchantApi.PayoutAddressChangeView>> history(
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "20") int size) {
        return ApiResponse.ok(payoutAddressChangeService.history(CurrentUser.requireId(), page, size));
    }

    public record PayoutAddressChangeRequest(
            @NotBlank
            @Pattern(regexp = "^0x[0-9a-f]{40}$",
                    message = "must be a lowercase 0x-prefixed 20-byte hex address")
            String newAddress,
            @NotNull Long chainId,
            @NotNull Instant issuedAt,
            @NotBlank @Size(max = 132) String signature) {
    }
}
