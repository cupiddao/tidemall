package com.tidemall.app.merchant.web;

import com.tidemall.common.core.BizException;
import com.tidemall.common.security.CurrentUser;
import com.tidemall.common.web.ApiResponse;
import com.tidemall.merchant.api.MerchantApi;
import com.tidemall.merchant.api.MerchantErrorCode;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

@RestController
@RequestMapping("/api/merchant/v1/merchants")
public class MerchantAccountController {

    private final MerchantApi merchantApi;

    public MerchantAccountController(MerchantApi merchantApi) {
        this.merchantApi = merchantApi;
    }

    @PostMapping
    public ApiResponse<MerchantApi.MerchantView> apply(@Valid @RequestBody ApplyRequest request) {
        MerchantApi.ApplyCommand command = new MerchantApi.ApplyCommand(
                request.name(), request.slug(), request.type(), request.payoutAddress(),
                request.contactName(), request.contactPhone(), request.kyc());
        return ApiResponse.ok(merchantApi.apply(CurrentUser.requireId(), command));
    }

    @GetMapping("/mine")
    public ApiResponse<MerchantApi.MerchantView> mine() {
        return merchantApi.findByOwner(CurrentUser.requireId())
                .map(ApiResponse::ok)
                .orElseThrow(() -> new BizException(MerchantErrorCode.MERCHANT_NOT_FOUND,
                        "no merchant application found"));
    }

    public record ApplyRequest(
            @NotBlank @Size(max = 80) String name,
            @NotBlank @Size(max = 64) String slug,
            @NotBlank String type,
            @NotBlank @Size(max = 42) String payoutAddress,
            @Size(max = 80) String contactName,
            @Size(max = 32) String contactPhone,
            Map<String, Object> kyc) {
    }
}
