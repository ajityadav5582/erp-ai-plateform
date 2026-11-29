package com.erp.business.finance.shared.security;

/**
 * Standard permissions for the Finance & Accounting module.
 */
public final class FinancePermissions {

    private FinancePermissions() {}

    /** View chart of accounts, vouchers, ledgers. */
    public static final String FINANCE_VIEW = "FINANCE_VIEW";

    /** Create accounts or draft journal vouchers. */
    public static final String FINANCE_CREATE = "FINANCE_CREATE";

    /** Update draft vouchers or account details. */
    public static final String FINANCE_UPDATE = "FINANCE_UPDATE";

    /** Post double-entry vouchers to General Ledger. */
    public static final String FINANCE_POST = "FINANCE_POST";

    /** Cancel/void posted vouchers. */
    public static final String FINANCE_CANCEL = "FINANCE_CANCEL";

    /** View financial reports (Trial Balance, P&L, Balance Sheet). */
    public static final String FINANCE_REPORT = "FINANCE_REPORT";

    /** Perform year-end financial closing and opening balance rollover. */
    public static final String FINANCE_CLOSE_YEAR = "FINANCE_CLOSE_YEAR";
}

