package com.tidemall.order.app;

import com.tidemall.common.core.BizException;
import com.tidemall.common.core.PageResult;
import com.tidemall.inventory.api.InventoryApi;
import com.tidemall.marketing.api.MarketingApi;
import com.tidemall.order.api.OrderApi;
import com.tidemall.order.api.OrderErrorCode;
import com.tidemall.order.domain.Order;
import com.tidemall.order.domain.OrderAfterSaleRepository;
import com.tidemall.order.domain.OrderItem;
import com.tidemall.order.domain.OrderItemRepository;
import com.tidemall.order.domain.OrderRepository;
import com.tidemall.order.domain.OrderStatus;
import com.tidemall.order.domain.OrderStatusHistoryRepository;
import com.tidemall.points.api.PointsPaymentApi;
import com.tidemall.pricing.api.PricingApi;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class OrderServiceTest {

    @Mock
    private OrderRepository orders;

    @Mock
    private OrderItemRepository orderItems;

    @Mock
    private OrderStatusHistoryRepository history;

    @Mock
    private OrderAfterSaleRepository afterSales;

    @Mock
    private PricingApi pricingApi;

    @Mock
    private InventoryApi inventoryApi;

    @Mock
    private MarketingApi marketingApi;

    @Mock
    private PointsPaymentApi pointsPaymentApi;

    private OrderService service;

    @BeforeEach
    void setUp() {
        service = new OrderService(orders, orderItems, history, afterSales, pricingApi, inventoryApi,
                marketingApi, new OrderProperties(), pointsPaymentApi);
    }

    @Test
    void createReservesStockAndSnapshotsQuote() {
        UUID buyerId = UUID.randomUUID();
        UUID merchantId = UUID.randomUUID();
        UUID skuId = UUID.randomUUID();
        PricingApi.Quote quote = quote(merchantId, skuId, 2);
        when(orders.findByBuyerIdAndIdempotencyKey(buyerId, "idem-1")).thenReturn(Optional.empty());
        when(pricingApi.quote(any())).thenReturn(quote);
        when(orders.save(any(Order.class))).thenAnswer(inv -> inv.getArgument(0));
        when(orderItems.save(any(OrderItem.class))).thenAnswer(inv -> inv.getArgument(0));
        when(history.save(any())).thenAnswer(inv -> inv.getArgument(0));

        OrderApi.OrderView view = service.create(buyerId, command(skuId, 2), "idem-1");

        assertThat(view.status()).isEqualTo("AWAITING_PAYMENT");
        assertThat(view.merchantId()).isEqualTo(merchantId);
        assertThat(view.totalMinor()).isEqualTo(2_000L);
        assertThat(view.items()).hasSize(1);
        verify(inventoryApi).reserve(skuId, 2);
        verify(orders).flush();
    }

    @Test
    void couponDiscountReducesTotalAndCommission() {
        UUID buyerId = UUID.randomUUID();
        UUID merchantId = UUID.randomUUID();
        UUID skuId = UUID.randomUUID();
        PricingApi.Quote quote = quote(merchantId, skuId, 1);
        when(orders.findByBuyerIdAndIdempotencyKey(buyerId, "idem-coupon")).thenReturn(Optional.empty());
        when(pricingApi.quote(any())).thenReturn(quote);
        when(marketingApi.applyCoupon(eq(buyerId), eq("SAVE100"), eq(1_000L), eq(merchantId), any()))
                .thenReturn(new MarketingApi.CouponApplication(UUID.randomUUID(), "SAVE100", 100L));
        when(orders.save(any(Order.class))).thenAnswer(inv -> inv.getArgument(0));
        when(orderItems.save(any(OrderItem.class))).thenAnswer(inv -> inv.getArgument(0));
        when(history.save(any())).thenAnswer(inv -> inv.getArgument(0));

        OrderApi.OrderView view = service.create(buyerId,
                new OrderApi.CreateOrderCommand(List.of(new OrderApi.OrderLine(skuId, 1)),
                        Map.of("receiverName", "张三", "phone", "1", "detail", "上海"), null, "SAVE100"),
                "idem-coupon");

        assertThat(view.discountMinor()).isEqualTo(100L);
        assertThat(view.totalMinor()).isEqualTo(900L);
        assertThat(view.commissionMinor()).isEqualTo(45L);
        verify(marketingApi).redeemCoupon(eq(buyerId), eq("SAVE100"), any());
    }

    @Test
    void createIsRejectedWhenOrderingDisabled() {
        OrderProperties disabled = new OrderProperties();
        disabled.setEnabled(false);
        OrderService degraded = new OrderService(orders, orderItems, history, afterSales, pricingApi,
                inventoryApi, marketingApi, disabled, pointsPaymentApi);
        UUID buyerId = UUID.randomUUID();

        assertThatThrownBy(() -> degraded.create(buyerId, command(UUID.randomUUID(), 1), "idem-x"))
                .isInstanceOf(BizException.class)
                .extracting(ex -> ((BizException) ex).errorCode())
                .isEqualTo(OrderErrorCode.ORDER_UNAVAILABLE);
        verifyNoInteractions(pricingApi, inventoryApi);
    }

    @Test
    void idempotentCreateReturnsExistingOrderWithoutReserving() {
        UUID buyerId = UUID.randomUUID();
        Order existing = Order.create("TM1", "idem-1", buyerId, UUID.randomUUID(), "USDT",
                1_000L, 0, 0, 1_000L, 50L, Map.of(), null, Instant.now().plusSeconds(900));
        when(orders.findByBuyerIdAndIdempotencyKey(buyerId, "idem-1")).thenReturn(Optional.of(existing));
        when(orderItems.findByOrderId(existing.getId())).thenReturn(List.of());

        OrderApi.OrderView view = service.create(buyerId, command(UUID.randomUUID(), 1), "idem-1");

        assertThat(view.orderNo()).isEqualTo("TM1");
        verifyNoInteractions(pricingApi);
        verifyNoInteractions(inventoryApi);
    }

    @Test
    void cancelReleasesReservedStock() {
        UUID buyerId = UUID.randomUUID();
        UUID skuId = UUID.randomUUID();
        Order order = order(buyerId);
        OrderItem item = OrderItem.fromQuote(order.getId(), quoteItem(order.getMerchantId(), skuId, 3));
        when(orders.findByOrderNoAndBuyerId(order.getOrderNo(), buyerId)).thenReturn(Optional.of(order));
        when(orderItems.findByOrderId(order.getId())).thenReturn(List.of(item));

        OrderApi.OrderView view = service.cancel(buyerId, order.getOrderNo());

        assertThat(view.status()).isEqualTo("CLOSED");
        verify(inventoryApi).release(skuId, 3);
    }

    @Test
    void closeExpiredReleasesStockForExpiredOrders() {
        UUID buyerId = UUID.randomUUID();
        UUID skuId = UUID.randomUUID();
        Order order = order(buyerId);
        OrderItem item = OrderItem.fromQuote(order.getId(), quoteItem(order.getMerchantId(), skuId, 1));
        when(orders.findByStatusAndPaymentDeadlineBeforeOrderByPaymentDeadlineAsc(
                eq(OrderStatus.AWAITING_PAYMENT), any(), any())).thenReturn(List.of(order));
        when(orderItems.findByOrderId(order.getId())).thenReturn(List.of(item));

        int closed = service.closeExpired(10);

        assertThat(closed).isEqualTo(1);
        assertThat(order.getStatus()).isEqualTo(OrderStatus.CLOSED);
        verify(inventoryApi).release(skuId, 1);
    }

    @Test
    void afterSaleRequiresCompletedOrder() {
        UUID buyerId = UUID.randomUUID();
        Order order = order(buyerId);
        when(orders.findByOrderNoAndBuyerId(order.getOrderNo(), buyerId)).thenReturn(Optional.of(order));

        assertThatThrownBy(() -> service.applyAfterSale(buyerId, order.getOrderNo(), "质量问题"))
                .isInstanceOf(BizException.class)
                .extracting(ex -> ((BizException) ex).errorCode())
                .isEqualTo(OrderErrorCode.ORDER_AFTERSALE_NOT_ALLOWED);
        verify(afterSales, never()).save(any());
    }

    @Test
    void listMerchantFiltersByOrderNoAndStatus() {
        UUID merchantId = UUID.randomUUID();
        Order order = Order.create("TM123", "idem-list", UUID.randomUUID(), merchantId, "USDT",
                1_000L, 0, 0, 1_000L, 50L, Map.of(), null, Instant.now().plusSeconds(900));
        when(orders.searchForMerchant(eq(merchantId), eq(OrderStatus.SHIPPED), eq("TM123"), any()))
                .thenReturn(new PageImpl<>(List.of(order), PageRequest.of(0, 20), 1));
        when(orderItems.findByOrderIdIn(any())).thenReturn(List.of());

        PageResult<OrderApi.OrderSummary> result =
                service.listMerchant(merchantId, "shipped", " TM123 ", 1, 20);

        assertThat(result.total()).isEqualTo(1);
        assertThat(result.items()).singleElement()
                .extracting(OrderApi.OrderSummary::orderNo).isEqualTo("TM123");
    }

    @Test
    void listMerchantTreatsBlankOrderNoAsNoFilter() {
        UUID merchantId = UUID.randomUUID();
        when(orders.searchForMerchant(eq(merchantId), isNull(), isNull(), any()))
                .thenReturn(new PageImpl<>(List.of(), PageRequest.of(0, 20), 0));

        PageResult<OrderApi.OrderSummary> result = service.listMerchant(merchantId, null, "   ", 1, 20);

        assertThat(result.items()).isEmpty();
        verify(orders).searchForMerchant(eq(merchantId), isNull(), isNull(), any());
    }

    @Test
    void listMerchantLegacyOverloadKeepsStatusOnlyQuery() {
        UUID merchantId = UUID.randomUUID();
        when(orders.searchForMerchant(eq(merchantId), eq(OrderStatus.PAID), isNull(), any()))
                .thenReturn(new PageImpl<>(List.of(), PageRequest.of(0, 20), 0));

        service.listMerchant(merchantId, "PAID", 1, 20);

        verify(orders).searchForMerchant(eq(merchantId), eq(OrderStatus.PAID), isNull(), any());
    }

    @Test
    void listMerchantRejectsOverlongOrderNo() {
        UUID merchantId = UUID.randomUUID();

        assertThatThrownBy(() -> service.listMerchant(merchantId, null, "T".repeat(65), 1, 20))
                .isInstanceOf(BizException.class)
                .extracting(ex -> ((BizException) ex).errorCode())
                .isEqualTo(com.tidemall.common.core.CommonErrorCode.VALIDATION_FAILED);
        verify(orders, never()).searchForMerchant(any(), any(), any(), any());
    }

    private static Order order(UUID buyerId) {
        return Order.create("TM" + UUID.randomUUID(), "idem-" + UUID.randomUUID(), buyerId,
                UUID.randomUUID(), "USDT", 1_000L, 0, 0, 1_000L, 50L,
                Map.of("receiverName", "张三", "phone", "1", "detail", "上海"), null,
                Instant.now().plusSeconds(900));
    }

    private static OrderApi.CreateOrderCommand command(UUID skuId, int qty) {
        return new OrderApi.CreateOrderCommand(List.of(new OrderApi.OrderLine(skuId, qty)),
                Map.of("receiverName", "张三", "phone", "13800000000", "detail", "上海市"), "尽快发货", null);
    }

    private static PricingApi.Quote quote(UUID merchantId, UUID skuId, int qty) {
        PricingApi.QuoteItem item = quoteItem(merchantId, skuId, qty);
        return new PricingApi.Quote(merchantId, "USDT", item.amountMinor(), 0, 0, item.amountMinor(),
                item.commissionMinor(), List.of(item));
    }

    private static PricingApi.QuoteItem quoteItem(UUID merchantId, UUID skuId, int qty) {
        long amount = 1_000L * qty;
        return new PricingApi.QuoteItem(skuId, UUID.randomUUID(), merchantId, "商品", "规格",
                Map.of(), null, 1_000L, qty, amount, 500, amount * 500 / 10_000);
    }
}
