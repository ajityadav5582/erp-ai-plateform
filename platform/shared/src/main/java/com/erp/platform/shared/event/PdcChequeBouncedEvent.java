package com.erp.platform.shared.event;

import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * Emitted when a pending/deposited PDC is bounced or cancelled from Customer Receipt or Supplier Payment.
 */
public record PdcChequeBouncedEvent(
        Long tenantId,
        Long companyId,
        Long branchId,
        Long fiscalYearId,
        String sourceType,
        Long sourceId,
        String sourceNumber,
        LocalDate actionDate,
        BigDecimal bounceCharges,
        String reason,
        String actor
) {
}
