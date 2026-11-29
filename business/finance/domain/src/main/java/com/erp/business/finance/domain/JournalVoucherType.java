package com.erp.business.finance.domain;

/**
 * Standard double-entry voucher types in Nepal.
 */
public enum JournalVoucherType {
    /**
     * General Journal Voucher (गोश्वारा भौचर - JV).
     * Used for adjustments, depreciation, accruals, stock shrinkage, and year-end transfers.
     */
    JOURNAL,

    /**
     * Payment Voucher (भुक्तानी भौचर - PV).
     * Payout from Cash or Bank account for expenses, asset purchase, or supplier payables.
     */
    PAYMENT,

    /**
     * Receipt Voucher (रसिद भौचर - RV).
     * Receipt into Cash or Bank account from customer receivables, sales, or capital.
     */
    RECEIPT,

    /**
     * Contra Voucher (बैंक/नगद रकमान्तर - CV).
     * Movement between Cash and Bank accounts (deposit, withdrawal, inter-bank transfer).
     */
    CONTRA
}

