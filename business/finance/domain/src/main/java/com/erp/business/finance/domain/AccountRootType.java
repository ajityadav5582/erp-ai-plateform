package com.erp.business.finance.domain;

/**
 * Top-level classification of accounts per Nepal Accounting Standards (NAS/NFRS).
 */
public enum AccountRootType {
    ASSET,
    LIABILITY,
    EQUITY,
    REVENUE,
    EXPENSE;

    /**
     * Whether an increase to this account root type is recorded as a Debit.
     * Assets and Expenses have normal Debit balances.
     * Liabilities, Equities, and Revenues have normal Credit balances.
     */
    public boolean isDebitNormal() {
        return this == ASSET || this == EXPENSE;
    }

    /**
     * Whether this account root type appears on the Balance Sheet (वासलात).
     */
    public boolean isBalanceSheet() {
        return this == ASSET || this == LIABILITY || this == EQUITY;
    }

    /**
     * Whether this account root type appears on the Profit & Loss Statement (नाफा नोक्सान हिसाब).
     */
    public boolean isProfitAndLoss() {
        return this == REVENUE || this == EXPENSE;
    }
}

