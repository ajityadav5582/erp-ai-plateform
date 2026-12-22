package com.erp.platform.shared.event;

import java.math.BigDecimal;
import java.time.LocalDate;

/** Inventory valuation produced by POS recipe ingredient deduction. */
public record PosRecipeCogsPostedEvent(
        Long tenantId,
        Long companyId,
        Long branchId,
        Long fiscalYearId,
        Long transactionId,
        String transactionNumber,
        LocalDate transactionDate,
        BigDecimal totalCogsCost
) {}
