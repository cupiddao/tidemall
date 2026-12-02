package com.tidemall.app.admin.web;

import com.tidemall.common.security.RequireRole;
import com.tidemall.common.web.ApiResponse;
import com.tidemall.payment.api.PaymentApi;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;

@RestController
@RequestMapping("/api/admin/v1")
@RequireRole("PLATFORM_ADMIN")
public class ReconciliationController {

    private final PaymentApi paymentApi;

    public ReconciliationController(PaymentApi paymentApi) {
        this.paymentApi = paymentApi;
    }

    @PostMapping("/recon:run")
    public ApiResponse<PaymentApi.ReconReportView> run(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date) {
        return ApiResponse.ok(paymentApi.reconcile(date == null ? LocalDate.now().minusDays(1) : date));
    }
}
