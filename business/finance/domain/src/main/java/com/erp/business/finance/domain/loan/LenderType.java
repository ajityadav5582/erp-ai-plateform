package com.erp.business.finance.domain.loan;

/**
 * Lender classification driving default TDS withholding rules under Nepal Income Tax Act 2058:
 * BANK and BFI are exempt from TDS withholding on interest under §88(4)(b);
 * PERSON, COMPANY, and OWNER require 15% TDS withholding under §88(1) unless overridden.
 */
public enum LenderType {
    BANK,
    BFI,
    PERSON,
    COMPANY,
    OWNER;

    public boolean isTdsWithholdingDefault() {
        return this != BANK && this != BFI;
    }
}
