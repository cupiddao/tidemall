package com.tidemall.app.merchant.web;

import com.tidemall.common.core.BizException;
import com.tidemall.common.core.CommonErrorCode;
import com.tidemall.common.security.CurrentUser;
import com.tidemall.merchant.api.MerchantApi;
import org.springframework.stereotype.Component;

import java.util.UUID;

@Component
public class MerchantScope {

    private final MerchantApi merchantApi;

    public MerchantScope(MerchantApi merchantApi) {
        this.merchantApi = merchantApi;
    }

    public UUID require(String merchantIdHeader) {
        if (merchantIdHeader == null || merchantIdHeader.isBlank()) {
            throw new BizException(CommonErrorCode.VALIDATION_FAILED, "X-Merchant-Id header is required");
        }
        UUID merchantId;
        try {
            merchantId = UUID.fromString(merchantIdHeader.trim());
        } catch (IllegalArgumentException ex) {
            throw new BizException(CommonErrorCode.VALIDATION_FAILED, "invalid X-Merchant-Id header");
        }
        merchantApi.requireMember(merchantId, CurrentUser.requireId());
        return merchantId;
    }
}
