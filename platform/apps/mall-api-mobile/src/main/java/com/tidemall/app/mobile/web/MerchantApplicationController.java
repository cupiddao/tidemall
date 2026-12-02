package com.tidemall.app.mobile.web;

import com.tidemall.common.security.CurrentUser;
import com.tidemall.common.web.ApiResponse;
import com.tidemall.merchant.api.MerchantApi;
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
@RequestMapping("/api/app/v1/merchant-application")
public class MerchantApplicationController {

    private final MerchantApi merchantApi;

    public MerchantApplicationController(MerchantApi merchantApi) {
        this.merchantApi = merchantApi;
    }

    @GetMapping
    public ApiResponse<MerchantApi.MerchantView> mine() {
        return ApiResponse.ok(merchantApi.findByOwner(CurrentUser.requireId()).orElse(null));
    }

    @PostMapping
    public ApiResponse<MerchantApi.MerchantView> apply(@Valid @RequestBody ApplyRequest request) {
        MerchantApi.ApplyCommand command = new MerchantApi.ApplyCommand(
                request.name(), request.slug(), request.type(), request.payoutAddress(),
                request.contactName(), request.contactPhone(), request.kyc());
        return ApiResponse.ok(merchantApi.apply(CurrentUser.requireId(), command));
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
