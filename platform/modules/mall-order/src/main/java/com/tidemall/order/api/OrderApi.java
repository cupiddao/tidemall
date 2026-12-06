package com.tidemall.order.api;

import com.tidemall.common.core.PageResult;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

public interface OrderApi {

    OrderView create(UUID buyerId, CreateOrderCommand command, String idempotencyKey);

    /** 下单并直接积分支付（无链上支付）。 */
    OrderView createPaidWithPoints(UUID buyerId, CreatePointsOrderCommand command, String idempotencyKey);

    OrderView get(UUID buyerId, String orderNo);

    OrderView getForMerchant(UUID merchantId, String orderNo);

    /**
     * Platform-admin lookup without buyer / merchant scope.
     */
    OrderView getForAdmin(String orderNo);

    List<StatusHistoryView> getStatusHistory(String orderNo);

    PageResult<AdminOrderView> searchOrders(String status, String orderNo, UUID merchantId, UUID buyerId,
                                            Instant createdFrom, Instant createdTo, int page, int size);

    boolean hasAwaitingPaymentOrder(UUID merchantId);

    PageResult<AfterSaleAdminView> searchAfterSales(String status, int page, int size);

    PageResult<OrderSummary> listBuyer(UUID buyerId, String status, int page, int size);

    /**
     * Backwards-compatible overload: merchant listing without an order-number filter.
     */
    default PageResult<OrderSummary> listMerchant(UUID merchantId, String status, int page, int size) {
        return listMerchant(merchantId, status, null, page, size);
    }

    /**
     * Merchant listing filtered by status and (optionally) a case-insensitive order-number fragment.
     * {@code orderNo} is matched as a contains pattern with LIKE wildcards escaped.
     */
    PageResult<OrderSummary> listMerchant(UUID merchantId, String status, String orderNo, int page, int size);

    OrderView cancel(UUID buyerId, String orderNo);

    int closeExpired(int limit);

    AfterSaleView applyAfterSale(UUID buyerId, String orderNo, String reason);

    AfterSaleView getAfterSale(UUID buyerId, String orderNo);

    AfterSaleView decideAfterSale(String aftersaleNo, UUID reviewerId, UUID merchantId,
                                  boolean approve, String note);

    /** 平台审批通过售后：退回本单积分并完成退款。 */
    AfterSaleView approveAfterSaleWithPoints(String aftersaleNo, UUID reviewerId, String note);

    List<AfterSaleView> listAfterSales(UUID merchantId, String status, int limit);

    OrderView ship(UUID merchantId, String orderNo);

    OrderView confirmReceipt(UUID buyerId, String orderNo);

    OrderView completeBySystem(UUID orderId);

    OrderView markRefunded(UUID orderId, String txHash);

    List<SettlementOrder> listSettlementOrders(UUID merchantId);

    List<SettlementOrder> listSettlementOrders(int limit);

    SettlementOrder getSettlementOrder(UUID orderId);

    PaymentOrder getForPayment(String orderNo);

    boolean markPaid(UUID orderId, String txHash);

    String getStatus(UUID orderId);

    record PaymentOrder(UUID id,
                        String orderNo,
                        UUID buyerId,
                        UUID merchantId,
                        String status,
                        long totalMinor,
                        String currency,
                        int commissionBps,
                        Instant paymentDeadline) {
    }

    record CreatePointsOrderCommand(@Valid List<OrderLine> items,
                                    Map<String, Object> address,
                                    @Size(max = 200) String buyerNote,
                                    @NotBlank String paymentPassword) {
    }

    record CreateOrderCommand(@Valid List<OrderLine> items,
                              Map<String, Object> address,
                              @Size(max = 200) String buyerNote,
                              @Size(max = 32) String couponCode) {
    }

    record OrderLine(@NotNull UUID skuId, @Min(1) int qty) {
    }

    record OrderItemView(UUID id,
                         UUID spuId,
                         UUID skuId,
                         String spuTitle,
                         String skuTitle,
                         Map<String, Object> skuAttrs,
                         String imageUrl,
                         long unitPriceMinor,
                         int qty,
                         long amountMinor,
                         int commissionBps,
                         long commissionMinor) {
    }

    record OrderView(UUID id,
                     String orderNo,
                     UUID buyerId,
                     UUID merchantId,
                     String status,
                     String currency,
                     long subtotalMinor,
                     long shippingMinor,
                     long discountMinor,
                     long totalMinor,
                     long commissionMinor,
                     Map<String, Object> address,
                     String buyerNote,
                     Instant paymentDeadline,
                     Instant paidAt,
                     Instant createdAt,
                     List<OrderItemView> items) {
    }

    record OrderSummary(UUID id,
                        String orderNo,
                        UUID merchantId,
                        String status,
                        long totalMinor,
                        int itemCount,
                        Instant paymentDeadline,
                        Instant createdAt) {
    }

    record AfterSaleView(UUID id,
                         String aftersaleNo,
                         String orderNo,
                         String status,
                         String reason,
                         Instant createdAt,
                         Instant decidedAt,
                         String decisionNote) {
    }

    /**
     * Admin-facing order row; deliberately flat and free of item lines.
     */
    record AdminOrderView(UUID id,
                          String orderNo,
                          UUID buyerId,
                          UUID merchantId,
                          String status,
                          String currency,
                          long totalMinor,
                          long commissionMinor,
                          Instant paymentDeadline,
                          Instant paidAt,
                          Instant completedAt,
                          Instant createdAt) {
    }

    record StatusHistoryView(UUID orderId,
                             String fromStatus,
                             String toStatus,
                             String actor,
                             String reason,
                             Instant createdAt) {
    }

    record AfterSaleAdminView(UUID id,
                              String aftersaleNo,
                              String orderNo,
                              UUID orderId,
                              UUID merchantId,
                              UUID buyerId,
                              String orderStatus,
                              long orderTotalMinor,
                              String status,
                              String reason,
                              Instant createdAt,
                              UUID decidedBy,
                              Instant decidedAt,
                              String decisionNote) {
    }

    record SettlementOrder(UUID id,
                           String orderNo,
                           UUID merchantId,
                           String status,
                           long totalMinor,
                           long commissionMinor,
                           Instant paidAt,
                           Instant completedAt) {
    }
}
