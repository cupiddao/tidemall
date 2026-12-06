package com.tidemall.app.mobile.web;

import com.tidemall.common.core.PageResult;
import com.tidemall.common.security.CurrentUser;
import com.tidemall.common.web.ApiResponse;
import com.tidemall.fulfillment.api.FulfillmentApi;
import com.tidemall.order.api.OrderApi;
import com.tidemall.settlement.api.SettlementApi;
import jakarta.validation.Valid;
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
@RequestMapping("/api/app/v1/orders")
public class OrderController {

    private final OrderApi orderApi;
    private final FulfillmentApi fulfillmentApi;
    private final SettlementApi settlementApi;

    public OrderController(OrderApi orderApi, FulfillmentApi fulfillmentApi, SettlementApi settlementApi) {
        this.orderApi = orderApi;
        this.fulfillmentApi = fulfillmentApi;
        this.settlementApi = settlementApi;
    }

    @PostMapping
    public ApiResponse<OrderApi.OrderView> create(
            @RequestHeader(name = "Idempotency-Key", required = false) String idempotencyKey,
            @Valid @RequestBody OrderApi.CreateOrderCommand command) {
        return ApiResponse.ok(orderApi.create(CurrentUser.requireId(), command, idempotencyKey));
    }

    @PostMapping(":points")
    public ApiResponse<OrderApi.OrderView> createWithPoints(
            @RequestHeader(name = "Idempotency-Key", required = false) String idempotencyKey,
            @Valid @RequestBody OrderApi.CreatePointsOrderCommand command) {
        return ApiResponse.ok(orderApi.createPaidWithPoints(CurrentUser.requireId(), command,
                idempotencyKey == null ? UUID.randomUUID().toString() : idempotencyKey));
    }

    @GetMapping
    public ApiResponse<PageResult<OrderApi.OrderSummary>> list(
            @RequestParam(required = false) String status,
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "20") int size) {
        return ApiResponse.ok(orderApi.listBuyer(CurrentUser.requireId(), status, page, size));
    }

    @GetMapping("/{orderNo}")
    public ApiResponse<OrderApi.OrderView> detail(@PathVariable String orderNo) {
        return ApiResponse.ok(orderApi.get(CurrentUser.requireId(), orderNo));
    }

    @PostMapping("/{orderNo}:cancel")
    public ApiResponse<OrderApi.OrderView> cancel(@PathVariable String orderNo) {
        return ApiResponse.ok(orderApi.cancel(CurrentUser.requireId(), orderNo));
    }

    @PostMapping("/{orderNo}:confirm")
    public ApiResponse<OrderApi.OrderView> confirm(@PathVariable String orderNo) {
        OrderApi.OrderView order = orderApi.confirmReceipt(CurrentUser.requireId(), orderNo);
        fulfillmentApi.markDelivered(order.id());
        settlementApi.syncOrder(order.id());
        return ApiResponse.ok(order);
    }

    @GetMapping("/{orderNo}/shipment")
    public ApiResponse<FulfillmentApi.ShipmentView> shipment(@PathVariable String orderNo) {
        return ApiResponse.ok(fulfillmentApi.getForBuyer(CurrentUser.requireId(), orderNo));
    }
}
