package com.tidemall.order.app;

import com.tidemall.common.core.BizException;
import com.tidemall.common.core.CommonErrorCode;
import com.tidemall.inventory.api.InventoryApi;
import com.tidemall.marketing.api.MarketingApi;
import com.tidemall.order.api.OrderApi;
import com.tidemall.order.domain.Order;
import com.tidemall.order.domain.OrderAfterSale;
import com.tidemall.order.domain.OrderAfterSaleRepository;
import com.tidemall.order.domain.OrderItemRepository;
import com.tidemall.order.domain.OrderRepository;
import com.tidemall.order.domain.OrderStatus;
import com.tidemall.order.domain.OrderStatusHistory;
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

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class OrderAdminQueryTest {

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
    void searchOrdersAppliesFiltersAndReturnsPage() {
        Order order = order();
        Instant from = Instant.parse("2026-10-01T00:00:00Z");
        Instant to = Instant.parse("2026-10-31T00:00:00Z");
        when(orders.search(eq(order.getOrderNo()), eq(OrderStatus.PAID), eq(order.getMerchantId()),
                eq(order.getBuyerId()), eq(from), eq(to), any()))
                .thenReturn(new PageImpl<>(List.of(order), PageRequest.of(0, 20), 1));

        var result = service.searchOrders("paid", "  " + order.getOrderNo() + "  ", order.getMerchantId(),
                order.getBuyerId(), from, to, 1, 20);

        assertThat(result.items()).singleElement().satisfies(view -> {
            assertThat(view.id()).isEqualTo(order.getId());
            assertThat(view.orderNo()).isEqualTo(order.getOrderNo());
            assertThat(view.buyerId()).isEqualTo(order.getBuyerId());
            assertThat(view.merchantId()).isEqualTo(order.getMerchantId());
            assertThat(view.status()).isEqualTo("AWAITING_PAYMENT");
            assertThat(view.currency()).isEqualTo("USDT");
            assertThat(view.totalMinor()).isEqualTo(1_000L);
            assertThat(view.commissionMinor()).isEqualTo(50L);
            assertThat(view.paymentDeadline()).isEqualTo(order.getPaymentDeadline());
        });
        assertThat(result.total()).isEqualTo(1);
        assertThat(result.hasNext()).isFalse();
    }

    @Test
    void searchOrdersRejectsTimeRangeLongerThanNinetyDays() {
        Instant from = Instant.parse("2026-01-01T00:00:00Z");
        Instant to = from.plus(Duration.ofDays(91));

        assertThatThrownBy(() -> service.searchOrders(null, null, null, null, from, to, 1, 20))
                .isInstanceOf(BizException.class)
                .extracting(ex -> ((BizException) ex).errorCode())
                .isEqualTo(CommonErrorCode.VALIDATION_FAILED);
        verifyNoInteractions(orders);
    }

    @Test
    void searchOrdersRejectsOversizedPage() {
        assertThatThrownBy(() -> service.searchOrders(null, null, null, null, null, null, 1, 101))
                .isInstanceOf(BizException.class)
                .extracting(ex -> ((BizException) ex).errorCode())
                .isEqualTo(CommonErrorCode.VALIDATION_FAILED);
        verifyNoInteractions(orders);
    }

    @Test
    void getStatusHistoryReturnsTimelineInOrder() {
        Order order = order();
        OrderStatusHistory created = OrderStatusHistory.of(order.getId(), null, "AWAITING_PAYMENT",
                "BUYER", "order created");
        OrderStatusHistory paid = OrderStatusHistory.of(order.getId(), "AWAITING_PAYMENT", "PAID",
                "CHAIN", "0xabc");
        when(orders.findByOrderNo(order.getOrderNo())).thenReturn(Optional.of(order));
        when(history.findByOrderIdOrderByCreatedAtAsc(order.getId())).thenReturn(List.of(created, paid));

        List<OrderApi.StatusHistoryView> timeline = service.getStatusHistory(order.getOrderNo());

        assertThat(timeline).hasSize(2);
        assertThat(timeline.getFirst().fromStatus()).isNull();
        assertThat(timeline.getFirst().toStatus()).isEqualTo("AWAITING_PAYMENT");
        assertThat(timeline.getLast().actor()).isEqualTo("CHAIN");
        assertThat(timeline.getLast().reason()).isEqualTo("0xabc");
    }

    @Test
    void searchAfterSalesReturnsOrderContextWithPagination() {
        Order order = order();
        OrderAfterSale afterSale = OrderAfterSale.request("AS1", order.getId(), order.getBuyerId(), "商品破损");
        when(afterSales.search(eq("REQUESTED"), any()))
                .thenReturn(new PageImpl<>(List.of(afterSale), PageRequest.of(0, 20), 1));
        when(orders.findAllByIds(List.of(order.getId()))).thenReturn(List.of(order));

        var result = service.searchAfterSales("requested", 1, 20);

        assertThat(result.items()).singleElement().satisfies(view -> {
            assertThat(view.aftersaleNo()).isEqualTo("AS1");
            assertThat(view.orderNo()).isEqualTo(order.getOrderNo());
            assertThat(view.orderId()).isEqualTo(order.getId());
            assertThat(view.merchantId()).isEqualTo(order.getMerchantId());
            assertThat(view.buyerId()).isEqualTo(order.getBuyerId());
            assertThat(view.orderStatus()).isEqualTo("AWAITING_PAYMENT");
            assertThat(view.orderTotalMinor()).isEqualTo(1_000L);
            assertThat(view.status()).isEqualTo("REQUESTED");
            assertThat(view.reason()).isEqualTo("商品破损");
        });
        assertThat(result.total()).isEqualTo(1);
        verify(orders).findAllByIds(List.of(order.getId()));
    }

    @Test
    void searchAfterSalesRejectsUnknownStatus() {
        assertThatThrownBy(() -> service.searchAfterSales("WHATEVER", 1, 20))
                .isInstanceOf(BizException.class)
                .extracting(ex -> ((BizException) ex).errorCode())
                .isEqualTo(CommonErrorCode.VALIDATION_FAILED);
        verifyNoInteractions(afterSales);
    }

    private static Order order() {
        return Order.create("TM" + UUID.randomUUID(), "idem-" + UUID.randomUUID(), UUID.randomUUID(),
                UUID.randomUUID(), "USDT", 1_000L, 0, 0, 1_000L, 50L,
                Map.of("receiverName", "张三", "phone", "1", "detail", "上海"), null,
                Instant.now().plusSeconds(900));
    }
}
