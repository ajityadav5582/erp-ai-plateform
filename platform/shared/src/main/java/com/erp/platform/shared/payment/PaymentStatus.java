package com.erp.platform.shared.payment;

/**
 * Lifecycle state of a centralized payment transaction.
 */
public enum PaymentStatus {
    INITIATED,
    PENDING,
    CONFIRMED,
    FAILED,
    EXPIRED,
    CANCELLED,
    REFUNDED
}
