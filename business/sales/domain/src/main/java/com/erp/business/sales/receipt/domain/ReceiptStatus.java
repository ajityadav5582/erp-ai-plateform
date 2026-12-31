package com.erp.business.sales.receipt.domain;

/** Lifecycle state of a customer receipt. */
public enum ReceiptStatus {
    /** A receipt whose funds have been confirmed and applied. */
    POSTED,
    /** A post-dated cheque awaiting clearance; it does not settle invoices yet. */
    PENDING_CLEARANCE,
    /** A post-dated cheque deposited to the bank for clearance. */
    DEPOSITED,
    /** A cheque was returned unpaid. */
    BOUNCED,
    /** Reversed after posting. */
    CANCELLED
}
