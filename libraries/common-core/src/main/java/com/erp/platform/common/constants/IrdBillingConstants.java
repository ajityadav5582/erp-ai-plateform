package com.erp.platform.common.constants;

import java.math.BigDecimal;
import java.math.RoundingMode;

/**
 * Shared Nepal IRD billing compliance constants and validation guards
 * reused across Sales Invoice and POS modules.
 */
public final class IrdBillingConstants {

    private IrdBillingConstants() {
    }

    /**
     * Nepal IRD Schedule 6 maximum grand total threshold (NPR 10,000) for an
     * Abbreviated Tax Invoice.
     */
    public static final BigDecimal ABBREVIATED_MAX_GRAND_TOTAL = new BigDecimal("10000");

    /**
     * Validates Nepal IRD Schedule 6 restrictions on Abbreviated Tax Invoices:
     * total cannot exceed 10,000 NPR and no line may carry excise duty.
     */
    public static void validateAbbreviatedTaxInvoice(BigDecimal grandTotal, boolean hasExciseDuty) {
        if (grandTotal != null && grandTotal.compareTo(ABBREVIATED_MAX_GRAND_TOTAL) > 0) {
            throw new IllegalArgumentException(
                    "ABBREVIATED_TAX_INVOICE cannot be issued when grand total ("
                            + grandTotal.setScale(2, RoundingMode.HALF_UP).toPlainString()
                            + " NPR) exceeds 10,000 NPR. Please issue a full TAX_INVOICE with buyer details (name, address, and PAN).");
        }
        if (hasExciseDuty) {
            throw new IllegalArgumentException(
                    "ABBREVIATED_TAX_INVOICE cannot be issued when any line has excise duty. "
                            + "Please issue a full TAX_INVOICE with buyer details (name, address, and PAN).");
        }
    }
}
