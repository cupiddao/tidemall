package com.tidemall.app.admin.web;

import com.tidemall.common.core.CommonErrorCode;
import com.tidemall.common.core.PageResult;
import com.tidemall.common.security.RequireRole;
import com.tidemall.common.web.ApiResponse;
import com.tidemall.payment.api.PaymentApi;
import com.tidemall.settlement.api.SettlementApi;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Size;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;

import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.UUID;
import java.util.function.IntFunction;

@RestController
@RequestMapping("/api/admin/v1/finance")
@RequireRole("PLATFORM_ADMIN")
public class FinanceAdminController {

    private static final int EXPORT_PAGE_SIZE = 100;
    private static final int MAX_EXPORT_ROWS = 10_000;

    private final PaymentApi paymentApi;
    private final SettlementApi settlementApi;

    public FinanceAdminController(PaymentApi paymentApi, SettlementApi settlementApi) {
        this.paymentApi = paymentApi;
        this.settlementApi = settlementApi;
    }

    @GetMapping("/recon/reports")
    public ApiResponse<PageResult<PaymentApi.ReconReportView>> reconReports(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "20") int size) {
        return ApiResponse.ok(paymentApi.listReconReports(from, to, page, size));
    }

    @GetMapping("/recon/reports/export")
    public ResponseEntity<byte[]> exportReconReports(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to) {
        List<PaymentApi.ReconReportView> reports = collect(page ->
                paymentApi.listReconReports(from, to, page, EXPORT_PAGE_SIZE));
        List<List<?>> rows = new ArrayList<>();
        for (PaymentApi.ReconReportView report : reports) {
            rows.add(Arrays.asList(report.reportDate(), report.chainId(), report.totalIntents(),
                    report.confirmedIntents(), report.mismatches(), report.createdAt()));
        }
        return CsvExport.csv("对账报告.csv",
                List.of("对账日期", "链ID", "支付意图数", "确认意图数", "差异数", "生成时间"),
                rows);
    }

    @GetMapping("/payments")
    public ApiResponse<PageResult<PaymentApi.PaymentIntentView>> payments(
            @RequestParam(required = false) String status,
            @RequestParam(required = false) String orderNo,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant createdFrom,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant createdTo,
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "20") int size) {
        return ApiResponse.ok(paymentApi.searchIntents(status, orderNo, createdFrom, createdTo, page, size));
    }

    @GetMapping("/payments/export")
    public ResponseEntity<byte[]> exportPayments(
            @RequestParam(required = false) String status,
            @RequestParam(required = false) String orderNo,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant createdFrom,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant createdTo) {
        List<PaymentApi.PaymentIntentView> intents = collect(page ->
                paymentApi.searchIntents(status, orderNo, createdFrom, createdTo, page, EXPORT_PAGE_SIZE));
        List<List<?>> rows = new ArrayList<>();
        for (PaymentApi.PaymentIntentView intent : intents) {
            rows.add(Arrays.asList(intent.orderNo(), intent.status(), intent.chainId(), intent.amountMinor(),
                    intent.feeBps(), intent.feeAmountMinor(), intent.merchantAddress(), intent.txHash(),
                    intent.confirmations(), intent.confirmedAt()));
        }
        return CsvExport.csv("支付流水.csv",
                List.of("订单号", "状态", "链ID", "金额(最小单位)", "手续费率(bps)", "手续费(最小单位)",
                        "商户地址", "交易哈希", "确认数", "确认时间"), rows);
    }

    @GetMapping("/ledger")
    public ApiResponse<PageResult<SettlementApi.LedgerEntryView>> ledger(
            @RequestParam(required = false) UUID merchantId,
            @RequestParam(required = false) UUID orderId,
            @RequestParam(required = false) String entryType,
            @RequestParam(required = false) String status,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant createdFrom,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant createdTo,
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "20") int size) {
        return ApiResponse.ok(settlementApi.searchEntries(merchantId, orderId, entryType, status,
                createdFrom, createdTo, page, size));
    }

    @GetMapping("/ledger/export")
    public ResponseEntity<byte[]> exportLedger(
            @RequestParam(required = false) UUID merchantId,
            @RequestParam(required = false) UUID orderId,
            @RequestParam(required = false) String entryType,
            @RequestParam(required = false) String status,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant createdFrom,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant createdTo) {
        List<SettlementApi.LedgerEntryView> entries = collect(page ->
                settlementApi.searchEntries(merchantId, orderId, entryType, status,
                        createdFrom, createdTo, page, EXPORT_PAGE_SIZE));
        List<List<?>> rows = new ArrayList<>();
        for (SettlementApi.LedgerEntryView entry : entries) {
            rows.add(Arrays.asList(entry.id(), entry.orderId(), entry.entryType(), entry.amountMinor(),
                    entry.status(), entry.availableAt(), entry.createdAt()));
        }
        return CsvExport.csv("结算账本.csv",
                List.of("账本ID", "订单ID", "记账类型", "金额(最小单位)", "状态", "可结算时间", "创建时间"),
                rows);
    }

    @GetMapping("/payouts")
    public ApiResponse<PageResult<SettlementApi.PayoutView>> payouts(
            @RequestParam(required = false) UUID merchantId,
            @RequestParam(required = false) String status,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant createdFrom,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant createdTo,
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "20") int size) {
        return ApiResponse.ok(settlementApi.searchPayouts(merchantId, status, createdFrom, createdTo, page, size));
    }

    @GetMapping("/payouts/export")
    public ResponseEntity<byte[]> exportPayouts(
            @RequestParam(required = false) UUID merchantId,
            @RequestParam(required = false) String status,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant createdFrom,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant createdTo) {
        List<SettlementApi.PayoutView> payouts = collect(page ->
                settlementApi.searchPayouts(merchantId, status, createdFrom, createdTo, page, EXPORT_PAGE_SIZE));
        List<List<?>> rows = new ArrayList<>();
        for (SettlementApi.PayoutView payout : payouts) {
            rows.add(Arrays.asList(payout.payoutNo(), payout.merchantId(), payout.payoutAddress(),
                    payout.amountMinor(), payout.status(), payout.txHash(), payout.submittedAt(),
                    payout.confirmedAt(), payout.createdAt()));
        }
        return CsvExport.csv("提现记录.csv",
                List.of("提现单号", "商户ID", "收款地址", "金额(最小单位)", "状态", "交易哈希",
                        "提交时间", "确认时间", "创建时间"), rows);
    }

    @PostMapping("/payouts/{payoutNo}:cancel")
    public ApiResponse<SettlementApi.PayoutView> cancelPayout(@PathVariable String payoutNo,
                                                              @Valid @RequestBody(required = false)
                                                              CancelPayoutRequest request) {
        return ApiResponse.ok(settlementApi.cancelPayout(payoutNo,
                request == null ? null : request.reason()));
    }

    public record CancelPayoutRequest(@Size(max = 500) String reason) {
    }

    private static <T> List<T> collect(IntFunction<PageResult<T>> loader) {
        List<T> items = new ArrayList<>();
        int page = 1;
        while (items.size() < MAX_EXPORT_ROWS) {
            PageResult<T> result = loader.apply(page++);
            items.addAll(result.items());
            if (!result.hasNext()) {
                break;
            }
        }
        return items.size() > MAX_EXPORT_ROWS ? items.subList(0, MAX_EXPORT_ROWS) : items;
    }

    @ExceptionHandler({MethodArgumentTypeMismatchException.class, HttpMessageNotReadableException.class})
    ResponseEntity<ApiResponse<Void>> handleBadParameter(Exception ex) {
        return ResponseEntity.badRequest()
                .body(ApiResponse.error(CommonErrorCode.VALIDATION_FAILED.code(), "invalid request parameter"));
    }
}
