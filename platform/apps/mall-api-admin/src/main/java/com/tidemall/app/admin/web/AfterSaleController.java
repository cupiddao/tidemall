package com.tidemall.app.admin.web;

import com.tidemall.common.core.PageResult;
import com.tidemall.common.security.CurrentUser;
import com.tidemall.common.security.RequireRole;
import com.tidemall.common.web.ApiResponse;
import com.tidemall.order.api.OrderApi;
import com.tidemall.payment.api.PaymentApi;
import jakarta.validation.constraints.Size;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/admin/v1/aftersales")
@RequireRole("PLATFORM_ADMIN")
public class AfterSaleController {

    private static final int DEFAULT_PAGE_SIZE = 20;

    private final OrderApi orderApi;
    private final PaymentApi paymentApi;

    public AfterSaleController(OrderApi orderApi, PaymentApi paymentApi) {
        this.orderApi = orderApi;
        this.paymentApi = paymentApi;
    }

    /**
     * Paginated admin view. The legacy {@code limit} parameter is still accepted and mapped to
     * {@code size} (page 1) so existing callers keep working.
     */
    @GetMapping
    public ApiResponse<PageResult<OrderApi.AfterSaleAdminView>> list(
            @RequestParam(required = false) String status,
            @RequestParam(required = false) Integer page,
            @RequestParam(required = false) Integer size,
            @RequestParam(required = false) Integer limit) {
        int resolvedPage = page == null ? 1 : page;
        int resolvedSize = size != null ? size : (limit != null ? limit : DEFAULT_PAGE_SIZE);
        return ApiResponse.ok(orderApi.searchAfterSales(status, resolvedPage, resolvedSize));
    }

    @PostMapping("/{aftersaleNo}:approve")
    public ApiResponse<DecisionResponse> approve(@PathVariable String aftersaleNo,
                                                 @RequestBody(required = false) DecisionRequest request) {
        OrderApi.AfterSaleView afterSale = orderApi.decideAfterSale(aftersaleNo, CurrentUser.requireId(),
                null, true, request == null ? null : request.note());
        return ApiResponse.ok(new DecisionResponse(afterSale, paymentApi.prepareRefund(afterSale.orderNo())));
    }

    @PostMapping("/{aftersaleNo}:reject")
    public ApiResponse<DecisionResponse> reject(@PathVariable String aftersaleNo,
                                                @RequestBody(required = false) DecisionRequest request) {
        OrderApi.AfterSaleView afterSale = orderApi.decideAfterSale(aftersaleNo, CurrentUser.requireId(),
                null, false, request == null ? null : request.note());
        return ApiResponse.ok(new DecisionResponse(afterSale, null));
    }

    public record DecisionRequest(@Size(max = 500) String note) {
    }

    public record DecisionResponse(OrderApi.AfterSaleView afterSale, PaymentApi.RefundView refund) {
    }
}
