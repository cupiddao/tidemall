package com.tidemall.app.mobile.web;

import com.tidemall.common.security.CurrentUser;
import com.tidemall.common.web.ApiResponse;
import com.tidemall.payment.api.PaymentApi;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/app/v1/orders/{orderNo}")
public class PaymentController {

    private final PaymentApi paymentApi;

    public PaymentController(PaymentApi paymentApi) {
        this.paymentApi = paymentApi;
    }

    @PostMapping("/payment-intent")
    public ApiResponse<PaymentApi.PaymentIntentView> createIntent(@PathVariable String orderNo) {
        return ApiResponse.ok(paymentApi.createOrGet(CurrentUser.requireId(), orderNo));
    }

    @GetMapping("/payment")
    public ApiResponse<PaymentApi.PaymentIntentView> payment(@PathVariable String orderNo) {
        return ApiResponse.ok(paymentApi.getByOrderNo(CurrentUser.requireId(), orderNo));
    }
}
