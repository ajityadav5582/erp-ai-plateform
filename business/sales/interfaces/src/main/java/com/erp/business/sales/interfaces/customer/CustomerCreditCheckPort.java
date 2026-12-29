package com.erp.business.sales.interfaces.customer;

import java.math.BigDecimal;

/**
 * Cross-module contract allowing POS checkout to validate a customer's credit
 * limit synchronously without coupling {@code business:pos:application} to
 * {@code business:sales:application}.
 */
public interface CustomerCreditCheckPort {

    void validateCreditLimit(Long tenantId, Long companyId, Long customerId,
                             BigDecimal newAmount, String documentRef);
}
