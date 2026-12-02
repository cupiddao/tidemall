package com.tidemall.app.mobile.web;

import com.tidemall.common.security.CurrentUser;
import com.tidemall.common.web.ApiResponse;
import com.tidemall.identity.api.PaymentPasswordApi;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/app/v1/payment-password")
public class PaymentPasswordController {

    private final PaymentPasswordApi paymentPasswordApi;

    public PaymentPasswordController(PaymentPasswordApi paymentPasswordApi) {
        this.paymentPasswordApi = paymentPasswordApi;
    }

    @GetMapping
    public ApiResponse<PaymentPasswordApi.StatusView> status() {
        return ApiResponse.ok(paymentPasswordApi.status(CurrentUser.requireId()));
    }

    @PostMapping
    public ApiResponse<Void> set(@Valid @RequestBody PaymentPasswordApi.SetCommand command) {
        paymentPasswordApi.set(CurrentUser.requireId(), command);
        return ApiResponse.ok(null);
    }

    @PutMapping
    public ApiResponse<Void> change(@Valid @RequestBody PaymentPasswordApi.ChangeCommand command) {
        paymentPasswordApi.change(CurrentUser.requireId(), command);
        return ApiResponse.ok(null);
    }
}
