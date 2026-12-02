package com.tidemall.app.merchant.web;

import com.tidemall.common.security.CurrentUser;
import com.tidemall.common.web.ApiResponse;
import com.tidemall.order.api.OrderApi;
import com.tidemall.payment.api.PaymentApi;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Size;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/merchant/v1/aftersales")
public class AfterSaleController {

    private final OrderApi orderApi;
    private final PaymentApi paymentApi;
    private final MerchantScope merchantScope;

    public AfterSaleController(OrderApi orderApi, PaymentApi paymentApi, MerchantScope merchantScope) {
        this.orderApi = orderApi;
        this.paymentApi = paymentApi;
        this.merchantScope = merchantScope;
    }

    @GetMapping
    public ApiResponse<List<OrderApi.AfterSaleView>> list(
            @RequestHeader(name = "X-Merchant-Id", required = false) String merchantIdHeader,
            @RequestParam(required = false) String status,
            @RequestParam(defaultValue = "50") int limit) {
        UUID merchantId = merchantScope.require(merchantIdHeader);
        return ApiResponse.ok(orderApi.listAfterSales(merchantId, status, limit));
    }

    @PostMapping("/{aftersaleNo}:approve")
    public ApiResponse<DecisionResponse> approve(
            @RequestHeader(name = "X-Merchant-Id", required = false) String merchantIdHeader,
            @PathVariable String aftersaleNo,
            @RequestBody(required = false) DecisionRequest request) {
        UUID merchantId = merchantScope.require(merchantIdHeader);
        OrderApi.AfterSaleView afterSale = orderApi.decideAfterSale(aftersaleNo, CurrentUser.requireId(),
                merchantId, true, request == null ? null : request.note());
        return ApiResponse.ok(new DecisionResponse(afterSale,
                paymentApi.prepareRefund(afterSale.orderNo())));
    }

    @PostMapping("/{aftersaleNo}:reject")
    public ApiResponse<DecisionResponse> reject(
            @RequestHeader(name = "X-Merchant-Id", required = false) String merchantIdHeader,
            @PathVariable String aftersaleNo,
            @RequestBody(required = false) DecisionRequest request) {
        UUID merchantId = merchantScope.require(merchantIdHeader);
        OrderApi.AfterSaleView afterSale = orderApi.decideAfterSale(aftersaleNo, CurrentUser.requireId(),
                merchantId, false, request == null ? null : request.note());
        return ApiResponse.ok(new DecisionResponse(afterSale, null));
    }

    public record DecisionRequest(@Size(max = 500) String note) {
    }

    public record DecisionResponse(OrderApi.AfterSaleView afterSale, PaymentApi.RefundView refund) {
    }
}
