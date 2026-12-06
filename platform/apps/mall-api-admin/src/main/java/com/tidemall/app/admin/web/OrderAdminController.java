package com.tidemall.app.admin.web;

import com.tidemall.common.core.BizException;
import com.tidemall.common.core.CommonErrorCode;
import com.tidemall.common.core.PageResult;
import com.tidemall.common.security.RequireRole;
import com.tidemall.common.web.ApiResponse;
import com.tidemall.fulfillment.api.FulfillmentApi;
import com.tidemall.identity.api.AuthApi;
import com.tidemall.identity.api.UserApi;
import com.tidemall.order.api.OrderApi;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * Platform-admin order read model. Read-only by design: payment / refund facts are owned by the
 * chain indexer and state machines, never by an operator.
 */
@RestController
@RequestMapping("/api/admin/v1/orders")
@RequireRole("PLATFORM_ADMIN")
public class OrderAdminController {

    private final OrderApi orderApi;
    private final FulfillmentApi fulfillmentApi;
    private final UserApi userApi;

    public OrderAdminController(OrderApi orderApi, FulfillmentApi fulfillmentApi, UserApi userApi) {
        this.orderApi = orderApi;
        this.fulfillmentApi = fulfillmentApi;
        this.userApi = userApi;
    }

    @GetMapping
    public ApiResponse<PageResult<OrderApi.AdminOrderView>> list(
            @RequestParam(required = false) String status,
            @RequestParam(required = false) String orderNo,
            @RequestParam(required = false) UUID merchantId,
            @RequestParam(required = false) UUID buyerId,
            @RequestParam(required = false) String walletAddress,
            @RequestParam(required = false)
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant createdFrom,
            @RequestParam(required = false)
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant createdTo,
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "20") int size) {
        UUID resolvedBuyerId = buyerId;
        if (walletAddress != null && !walletAddress.isBlank()) {
            resolvedBuyerId = userApi.findByWallet(walletAddress)
                    .map(AuthApi.UserView::id)
                    .orElse(null);
            if (resolvedBuyerId == null) {
                if (page < 1 || size < 1 || size > 100) {
                    throw new BizException(CommonErrorCode.VALIDATION_FAILED,
                            "page must be >= 1 and size must be between 1 and 100");
                }
                return ApiResponse.ok(new PageResult<>(List.of(), page, size, 0));
            }
        }
        return ApiResponse.ok(orderApi.searchOrders(status, orderNo, merchantId, resolvedBuyerId,
                createdFrom, createdTo, page, size));
    }

    @GetMapping("/{orderNo}")
    public ApiResponse<OrderDetail> detail(@PathVariable String orderNo) {
        OrderApi.OrderView order = orderApi.getForAdmin(orderNo);
        FulfillmentApi.ShipmentView shipment = fulfillmentApi.findShipment(order.id()).orElse(null);
        List<OrderApi.StatusHistoryView> timeline = orderApi.getStatusHistory(order.orderNo());
        return ApiResponse.ok(new OrderDetail(order, shipment, timeline));
    }

    @GetMapping("/{orderNo}/history")
    public ApiResponse<List<OrderApi.StatusHistoryView>> history(@PathVariable String orderNo) {
        return ApiResponse.ok(orderApi.getStatusHistory(orderNo));
    }

    public record OrderDetail(OrderApi.OrderView order,
                              FulfillmentApi.ShipmentView shipment,
                              List<OrderApi.StatusHistoryView> timeline) {
    }

    @ExceptionHandler({MethodArgumentTypeMismatchException.class, HttpMessageNotReadableException.class})
    ResponseEntity<ApiResponse<Void>> handleBadParameter(Exception ex) {
        return ResponseEntity.badRequest()
                .body(ApiResponse.error(CommonErrorCode.VALIDATION_FAILED.code(), "invalid request parameter"));
    }
}
