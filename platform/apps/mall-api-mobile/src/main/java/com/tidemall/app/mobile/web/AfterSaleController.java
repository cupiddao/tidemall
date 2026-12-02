package com.tidemall.app.mobile.web;

import com.tidemall.common.security.CurrentUser;
import com.tidemall.common.web.ApiResponse;
import com.tidemall.order.api.OrderApi;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/app/v1/aftersales")
public class AfterSaleController {

    private final OrderApi orderApi;

    public AfterSaleController(OrderApi orderApi) {
        this.orderApi = orderApi;
    }

    @PostMapping
    public ApiResponse<OrderApi.AfterSaleView> apply(@Valid @RequestBody AfterSaleRequest request) {
        return ApiResponse.ok(orderApi.applyAfterSale(
                CurrentUser.requireId(), request.orderNo(), request.reason()));
    }

    @GetMapping("/orders/{orderNo}")
    public ApiResponse<OrderApi.AfterSaleView> detail(@PathVariable String orderNo) {
        return ApiResponse.ok(orderApi.getAfterSale(CurrentUser.requireId(), orderNo));
    }

    public record AfterSaleRequest(@NotBlank String orderNo,
                                   @NotBlank @Size(max = 500) String reason) {
    }
}
