package com.tidemall.app.merchant.web;

import com.tidemall.common.core.PageResult;
import com.tidemall.common.web.ApiResponse;
import com.tidemall.fulfillment.api.FulfillmentApi;
import com.tidemall.order.api.OrderApi;
import jakarta.validation.Valid;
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
@RequestMapping("/api/merchant/v1/orders")
public class OrderController {

    private final OrderApi orderApi;
    private final FulfillmentApi fulfillmentApi;
    private final MerchantScope merchantScope;

    public OrderController(OrderApi orderApi, FulfillmentApi fulfillmentApi, MerchantScope merchantScope) {
        this.orderApi = orderApi;
        this.fulfillmentApi = fulfillmentApi;
        this.merchantScope = merchantScope;
    }

    @GetMapping
    public ApiResponse<PageResult<OrderApi.OrderSummary>> list(
            @RequestHeader(name = "X-Merchant-Id", required = false) String merchantIdHeader,
            @RequestParam(required = false) String status,
            @RequestParam(required = false) String orderNo,
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "20") int size) {
        UUID merchantId = merchantScope.require(merchantIdHeader);
        return ApiResponse.ok(orderApi.listMerchant(merchantId, status, orderNo, page, size));
    }

    @GetMapping("/{orderNo}/shipment")
    public ApiResponse<FulfillmentApi.ShipmentView> shipment(
            @RequestHeader(name = "X-Merchant-Id", required = false) String merchantIdHeader,
            @PathVariable String orderNo) {
        UUID merchantId = merchantScope.require(merchantIdHeader);
        // 200 + data=null means "order exists for this merchant but is not shipped yet";
        // an order outside the merchant scope raises ORDER_NOT_FOUND (404).
        return ApiResponse.ok(fulfillmentApi.findForMerchant(merchantId, orderNo).orElse(null));
    }

    @GetMapping("/{orderNo}")
    public ApiResponse<OrderApi.OrderView> detail(
            @RequestHeader(name = "X-Merchant-Id", required = false) String merchantIdHeader,
            @PathVariable String orderNo) {
        UUID merchantId = merchantScope.require(merchantIdHeader);
        return ApiResponse.ok(orderApi.getForMerchant(merchantId, orderNo));
    }

    @PostMapping("/{orderNo}:ship")
    public ApiResponse<FulfillmentApi.ShipmentView> ship(
            @RequestHeader(name = "X-Merchant-Id", required = false) String merchantIdHeader,
            @PathVariable String orderNo,
            @Valid @RequestBody ShipRequest request) {
        UUID merchantId = merchantScope.require(merchantIdHeader);
        return ApiResponse.ok(fulfillmentApi.ship(merchantId, orderNo, request.carrier(), request.trackingNo()));
    }

    public record ShipRequest(@NotBlank @Size(max = 64) String carrier,
                              @NotBlank @Size(max = 64) String trackingNo) {
    }
}
