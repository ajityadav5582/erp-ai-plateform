package com.erp.platform.shared.finance;

import java.math.BigDecimal;

/**
 * Cross-module port allowing {@code business:finance} to settle a linked credit
 * {@code PurchaseInvoice} when creating a {@code STRAIGHT_TO_SUPPLIER} Hire Purchase loan.
 */
public interface LoanPurchaseBillPort {

    void settlePurchaseBillByLoan(Long tenantId, Long companyId, Long purchaseBillId,
                                  BigDecimal financedAmount, String loanNumber);
}
