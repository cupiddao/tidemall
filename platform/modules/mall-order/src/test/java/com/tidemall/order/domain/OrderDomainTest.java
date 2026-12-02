package com.tidemall.order.domain;

import com.tidemall.common.core.BizException;
import com.tidemall.order.api.OrderErrorCode;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class OrderDomainTest {

    @Test
    void followsHappyPathTransitions() {
        Order order = order();
        order.transition(OrderStatus.PAID, "PAYMENT");
        assertThat(order.getPaidAt()).isNotNull();

        order.transition(OrderStatus.FULFILLING, "MERCHANT");
        order.transition(OrderStatus.SHIPPED, "MERCHANT");
        order.transition(OrderStatus.COMPLETED, "BUYER");
        assertThat(order.getCompletedAt()).isNotNull();
        order.transition(OrderStatus.AFTER_SALE, "BUYER");
        order.transition(OrderStatus.REFUNDING, "PLATFORM");
        order.transition(OrderStatus.REFUNDED, "CHAIN");
        assertThat(order.getStatus().isTerminal()).isTrue();
    }

    @Test
    void rejectsIllegalTransition() {
        Order order = order();
        assertThatThrownBy(() -> order.transition(OrderStatus.SHIPPED, "MERCHANT"))
                .isInstanceOf(BizException.class)
                .extracting(ex -> ((BizException) ex).errorCode())
                .isEqualTo(OrderErrorCode.ORDER_ILLEGAL_STATE);
    }

    @Test
    void cancelOnlyFromAwaitingPayment() {
        Order order = order();
        order.transition(OrderStatus.PAID, "PAYMENT");

        assertThatThrownBy(() -> order.cancel("BUYER"))
                .isInstanceOf(BizException.class)
                .extracting(ex -> ((BizException) ex).errorCode())
                .isEqualTo(OrderErrorCode.ORDER_NOT_CANCELLABLE);
    }

    @Test
    void cancelIsIdempotentOnceClosed() {
        Order order = order();
        order.cancel("BUYER");
        assertThat(order.getStatus()).isEqualTo(OrderStatus.CLOSED);

        order.cancel("BUYER");
        assertThat(order.getStatus()).isEqualTo(OrderStatus.CLOSED);
    }

    @Test
    void shipAndCompletePreservesCompletionTimestamp() {
        Order order = order();
        order.transition(OrderStatus.PAID, "PAYMENT");
        order.ship("MERCHANT");
        assertThat(order.getStatus()).isEqualTo(OrderStatus.SHIPPED);
        order.complete("BUYER");
        Instant completedAt = order.getCompletedAt();
        assertThat(completedAt).isNotNull();

        order.transition(OrderStatus.AFTER_SALE, "BUYER");
        order.transition(OrderStatus.COMPLETED, "MERCHANT");
        assertThat(order.getCompletedAt()).isEqualTo(completedAt);
    }

    @Test
    void afterSaleDecisionsSetAuditFields() {
        OrderAfterSale afterSale = OrderAfterSale.request("AS1", UUID.randomUUID(), UUID.randomUUID(), "bad");
        UUID reviewer = UUID.randomUUID();
        afterSale.approve(reviewer, "ok");
        assertThat(afterSale.getStatus()).isEqualTo(OrderAfterSale.STATUS_APPROVED);
        assertThat(afterSale.getDecidedBy()).isEqualTo(reviewer);
        assertThat(afterSale.getDecidedAt()).isNotNull();

        OrderAfterSale rejected = OrderAfterSale.request("AS2", UUID.randomUUID(), UUID.randomUUID(), "bad");
        rejected.reject(reviewer, "no");
        assertThat(rejected.getStatus()).isEqualTo(OrderAfterSale.STATUS_REJECTED);
    }

    static Order order() {
        return Order.create("TM1", "idem-1", UUID.randomUUID(), UUID.randomUUID(), "USDT",
                1_000L, 0, 0, 1_000L, 50L, Map.of("receiverName", "张三", "phone", "1", "detail", "上海"),
                null, Instant.now().plusSeconds(900));
    }
}
