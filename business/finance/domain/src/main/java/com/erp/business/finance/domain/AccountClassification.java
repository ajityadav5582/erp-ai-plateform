package com.erp.business.finance.domain;

/**
 * Explicit accounting classification (खाता वर्गीकरण) for leaf accounts.
 * Eliminates fragile account-code prefix heuristics (such as code.startsWith("10") or groupCode.startsWith("5"))
 * and drives financial statement reporting, automated journal entry routing, control account reconciliation,
 * and cash flow activities.
 */
public enum AccountClassification {

    // -------------------------------------------------------------------------
    // ASSETS (1000s)
    // -------------------------------------------------------------------------
    CASH(AccountRootType.ASSET),
    BANK(AccountRootType.ASSET),
    DIGITAL_WALLET(AccountRootType.ASSET),
    CARD_CLEARING(AccountRootType.ASSET),
    ACCOUNTS_RECEIVABLE(AccountRootType.ASSET),
    INVENTORY(AccountRootType.ASSET),
    PREPAID_EXPENSE(AccountRootType.ASSET),
    INPUT_VAT(AccountRootType.ASSET),
    FIXED_ASSET(AccountRootType.ASSET),
    ACCUMULATED_DEPRECIATION(AccountRootType.ASSET),
    OTHER_CURRENT_ASSET(AccountRootType.ASSET),
    OTHER_NON_CURRENT_ASSET(AccountRootType.ASSET),

    // -------------------------------------------------------------------------
    // LIABILITIES (2000s)
    // -------------------------------------------------------------------------
    ACCOUNTS_PAYABLE(AccountRootType.LIABILITY),
    CUSTOMER_ADVANCE(AccountRootType.LIABILITY),
    OUTPUT_VAT(AccountRootType.LIABILITY),
    TDS_PAYABLE(AccountRootType.LIABILITY),
    DUTIES_AND_TAXES(AccountRootType.LIABILITY),
    PAYROLL_PAYABLE(AccountRootType.LIABILITY),
    SHORT_TERM_BORROWING(AccountRootType.LIABILITY),
    LONG_TERM_BORROWING(AccountRootType.LIABILITY),
    OTHER_CURRENT_LIABILITY(AccountRootType.LIABILITY),
    OTHER_NON_CURRENT_LIABILITY(AccountRootType.LIABILITY),

    // -------------------------------------------------------------------------
    // EQUITY (3000s)
    // -------------------------------------------------------------------------
    SHARE_CAPITAL(AccountRootType.EQUITY),
    RETAINED_EARNINGS(AccountRootType.EQUITY),
    DRAWINGS(AccountRootType.EQUITY),
    OTHER_EQUITY(AccountRootType.EQUITY),

    // -------------------------------------------------------------------------
    // REVENUE (4000s)
    // -------------------------------------------------------------------------
    OPERATING_REVENUE(AccountRootType.REVENUE),
    SALES_DISCOUNT(AccountRootType.REVENUE),
    SALES_RETURN(AccountRootType.REVENUE),
    NON_OPERATING_REVENUE(AccountRootType.REVENUE),

    // -------------------------------------------------------------------------
    // EXPENSE (5000s & 6000s)
    // -------------------------------------------------------------------------
    COST_OF_GOODS_SOLD(AccountRootType.EXPENSE),
    OPERATING_EXPENSE(AccountRootType.EXPENSE),
    PAYROLL_EXPENSE(AccountRootType.EXPENSE),
    DEPRECIATION_EXPENSE(AccountRootType.EXPENSE),
    FINANCIAL_EXPENSE(AccountRootType.EXPENSE),
    TAX_EXPENSE(AccountRootType.EXPENSE),
    OTHER_EXPENSE(AccountRootType.EXPENSE);

    private final AccountRootType rootType;

    AccountClassification(AccountRootType rootType) {
        this.rootType = rootType;
    }

    public AccountRootType getRootType() {
        return rootType;
    }

    public boolean isBankOrCash() {
        return this == CASH || this == BANK || this == DIGITAL_WALLET || this == CARD_CLEARING;
    }

    public boolean isControlAccount() {
        return this == ACCOUNTS_RECEIVABLE || this == ACCOUNTS_PAYABLE || this == CUSTOMER_ADVANCE;
    }

    public boolean isTaxOrDuty() {
        return this == INPUT_VAT || this == OUTPUT_VAT || this == TDS_PAYABLE || this == DUTIES_AND_TAXES;
    }

    public boolean isCogs() {
        return this == COST_OF_GOODS_SOLD;
    }

    public boolean isFixedAsset() {
        return this == FIXED_ASSET || this == ACCUMULATED_DEPRECIATION || this == OTHER_NON_CURRENT_ASSET;
    }

    public boolean isFinancing() {
        return this == SHARE_CAPITAL || this == RETAINED_EARNINGS || this == DRAWINGS || this == OTHER_EQUITY
                || this == SHORT_TERM_BORROWING || this == LONG_TERM_BORROWING;
    }

    /**
     * Fallback inference for legacy or untagged accounts based on root type and code patterns.
     */
    public static AccountClassification infer(AccountRootType rootType, String code, Boolean isBankOrCash) {
        if (rootType == null) {
            return OTHER_EXPENSE;
        }

        String safeCode = code != null ? code.trim().toUpperCase() : "";

        return switch (rootType) {
            case ASSET -> {
                if (Boolean.TRUE.equals(isBankOrCash)) {
                    if (safeCode.equals("1021")) yield DIGITAL_WALLET;
                    if (safeCode.equals("1022")) yield CARD_CLEARING;
                    if (safeCode.startsWith("101")) yield CASH;
                    yield BANK;
                }
                if (safeCode.startsWith("103")) yield ACCOUNTS_RECEIVABLE;
                if (safeCode.startsWith("104")) yield INVENTORY;
                if (safeCode.startsWith("12") || safeCode.startsWith("13")) yield FIXED_ASSET;
                yield OTHER_CURRENT_ASSET;
            }
            case LIABILITY -> {
                if (safeCode.startsWith("201")) yield ACCOUNTS_PAYABLE;
                if (safeCode.startsWith("202")) yield CUSTOMER_ADVANCE;
                if (safeCode.startsWith("203")) yield OUTPUT_VAT;
                if (safeCode.startsWith("204")) yield INPUT_VAT;
                if (safeCode.startsWith("205")) yield TDS_PAYABLE;
                if (safeCode.startsWith("23") || safeCode.startsWith("24")) yield LONG_TERM_BORROWING;
                yield OTHER_CURRENT_LIABILITY;
            }
            case EQUITY -> {
                if (safeCode.startsWith("301")) yield SHARE_CAPITAL;
                if (safeCode.startsWith("302")) yield RETAINED_EARNINGS;
                yield OTHER_EQUITY;
            }
            case REVENUE -> {
                if (safeCode.startsWith("402")) yield SALES_RETURN;
                if (safeCode.startsWith("403")) yield SALES_DISCOUNT;
                if (safeCode.startsWith("41")) yield NON_OPERATING_REVENUE;
                yield OPERATING_REVENUE;
            }
            case EXPENSE -> {
                if (safeCode.startsWith("5")) yield COST_OF_GOODS_SOLD;
                if (safeCode.startsWith("602")) yield PAYROLL_EXPENSE;
                if (safeCode.startsWith("605")) yield DEPRECIATION_EXPENSE;
                if (safeCode.startsWith("606")) yield FINANCIAL_EXPENSE;
                yield OPERATING_EXPENSE;
            }
        };
    }
}

