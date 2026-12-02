package com.tidemall.app.mobile.web;

import com.tidemall.common.security.CurrentUser;
import com.tidemall.common.web.ApiResponse;
import com.tidemall.pricing.api.PricingApi;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/app/v1/checkout")
public class CheckoutController {

    private final PricingApi pricingApi;

    public CheckoutController(PricingApi pricingApi) {
        this.pricingApi = pricingApi;
    }

    @PostMapping("/quote")
    public ApiResponse<PricingApi.Quote> quote(@Valid @RequestBody PricingApi.QuoteCommand command) {
        CurrentUser.requireId();
        return ApiResponse.ok(pricingApi.quote(command));
    }
}
