package com.erp.business.finance.domain;

/**
 * Lifecycle status of a journal voucher.
 */
public enum JournalVoucherStatus {
    /** Editable draft voucher. Not yet posted to the General Ledger. */
    DRAFT,

    /** Finalized double-entry voucher. Visible in General Ledger and Financial Statements. */
    POSTED,

    /** Voided voucher. Preserved for audit trail with cancellation reason. */
    CANCELLED
}

