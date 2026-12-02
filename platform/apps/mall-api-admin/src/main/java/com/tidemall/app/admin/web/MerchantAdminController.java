package com.tidemall.app.admin.web;

import com.tidemall.app.admin.chain.MerchantFeeSyncService;
import com.tidemall.common.core.PageResult;
import com.tidemall.common.security.CurrentUser;
import com.tidemall.common.security.RequireRole;
import com.tidemall.common.web.ApiResponse;
import com.tidemall.merchant.api.MerchantApi;
import com.tidemall.payment.api.PaymentApi;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

@RestController
@RequestMapping("/api/admin/v1/merchants")
@RequireRole("PLATFORM_ADMIN")
public class MerchantAdminController {

    private final MerchantApi merchantApi;
    private final PaymentApi paymentApi;
    private final MerchantFeeSyncService feeSync;

    public MerchantAdminController(MerchantApi merchantApi, PaymentApi paymentApi,
                                   MerchantFeeSyncService feeSync) {
        this.merchantApi = merchantApi;
        this.paymentApi = paymentApi;
        this.feeSync = feeSync;
    }

    @GetMapping
    public ApiResponse<PageResult<MerchantApi.MerchantView>> list(
            @RequestParam(required = false) String status,
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "20") int size) {
        return ApiResponse.ok(merchantApi.list(status, page, size));
    }

    @PostMapping("/{merchantId}:approve")
    public ApiResponse<MerchantApi.MerchantView> approve(@PathVariable UUID merchantId) {
        return ApiResponse.ok(merchantApi.approve(merchantId, CurrentUser.requireId()));
    }

    @PostMapping("/{merchantId}:reject")
    public ApiResponse<MerchantApi.MerchantView> reject(@PathVariable UUID merchantId,
                                                        @Valid @RequestBody ReviewRequest request) {
        return ApiResponse.ok(merchantApi.reject(merchantId, CurrentUser.requireId(), request.reason()));
    }

    @PostMapping("/{merchantId}:suspend")
    public ApiResponse<MerchantApi.MerchantView> suspend(@PathVariable UUID merchantId,
                                                         @Valid @RequestBody ReviewRequest request) {
        return ApiResponse.ok(merchantApi.suspend(merchantId, CurrentUser.requireId(), request.reason()));
    }

    @PostMapping("/{merchantId}:resume")
    public ApiResponse<MerchantApi.MerchantView> resume(@PathVariable UUID merchantId) {
        return ApiResponse.ok(merchantApi.resume(merchantId, CurrentUser.requireId()));
    }

    @GetMapping("/{merchantId}/commission")
    public ApiResponse<CommissionView> commission(@PathVariable UUID merchantId) {
        MerchantApi.MerchantView merchant = merchantApi.get(merchantId);
        return ApiResponse.ok(new CommissionView(merchant, feeSync.chainId(), feeSync.routerAddress(),
                feeSync.isEnabled()));
    }

    @PutMapping("/{merchantId}/commission")
    public ApiResponse<MerchantApi.MerchantView> updateCommission(@PathVariable UUID merchantId,
                                                                  @Valid @RequestBody CommissionRequest request) {
        MerchantApi.MerchantView current = merchantApi.get(merchantId);
        if (current.commissionBps() != request.commissionBps()) {
            paymentApi.requireCommissionChangeAllowed(merchantId, current.payoutAddress());
            feeSync.setMerchantFee(current.payoutAddress(), request.commissionBps());
        }
        return ApiResponse.ok(merchantApi.updateCommission(merchantId, request.commissionBps(),
                CurrentUser.requireId()));
    }

    public record ReviewRequest(@NotBlank @Size(max = 500) String reason) {
    }

    public record CommissionRequest(@NotNull @Min(0) @Max(1000) Integer commissionBps) {
    }

    public record CommissionView(MerchantApi.MerchantView merchant, long chainId, String routerAddress,
                                 boolean chainSyncEnabled) {
    }
}
