package com.tidemall.payment.domain;

public enum PaymentStatus {
    INITIATED,
    TX_SEEN,
    CONFIRMING,
    CONFIRMED,
    EXPIRED,
    REORGED,
    UNDERPAID,
    LATE_PAYMENT,
    REFUND_PENDING,
    REFUNDED;

    public boolean isTerminal() {
        return this == CONFIRMED || this == EXPIRED || this == REORGED || this == UNDERPAID
                || this == LATE_PAYMENT || this == REFUNDED;
    }
}
