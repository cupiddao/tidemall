package com.tidemall.order.domain;

import java.util.EnumSet;
import java.util.Set;

public enum OrderStatus {

    AWAITING_PAYMENT,
    PAID,
    FULFILLING,
    SHIPPED,
    COMPLETED,
    AFTER_SALE,
    REFUNDING,
    REFUNDED,
    CLOSED;

    public Set<OrderStatus> allowedTargets() {
        return switch (this) {
            case AWAITING_PAYMENT -> EnumSet.of(PAID, CLOSED);
            case PAID -> EnumSet.of(FULFILLING, REFUNDING);
            case FULFILLING -> EnumSet.of(SHIPPED);
            case SHIPPED -> EnumSet.of(COMPLETED);
            case COMPLETED -> EnumSet.of(AFTER_SALE);
            case AFTER_SALE -> EnumSet.of(REFUNDING, COMPLETED);
            case REFUNDING -> EnumSet.of(REFUNDED);
            case REFUNDED, CLOSED -> EnumSet.noneOf(OrderStatus.class);
        };
    }

    public boolean canTransitionTo(OrderStatus target) {
        return allowedTargets().contains(target);
    }

    public boolean isTerminal() {
        return this == REFUNDED || this == CLOSED;
    }
}
