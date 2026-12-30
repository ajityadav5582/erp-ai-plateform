package com.erp.platform.shared.payment;

/**
 * Originating ERP workflow for a centralized payment transaction.
 */
public enum PaymentSourceType {
    POS_ORDER,
    RESTAURANT_TABLE,
    SALES_INVOICE,
    CUSTOMER_RECEIPT,
    ADMIN_SMOKE_TEST
}

