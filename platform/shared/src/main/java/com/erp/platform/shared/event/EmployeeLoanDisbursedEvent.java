package com.erp.platform.shared.event;

import java.math.BigDecimal;
import java.time.LocalDate;

public record EmployeeLoanDisbursedEvent(
        Long tenantId,
        Long companyId,
        Long branchId,
        Long fiscalYearId,
        Long loanId,
        Long employeeId,
        String sourceReference,
        LocalDate disbursementDate,
        BigDecimal principalAmount,
        Long advanceReceivableAccountId,
        Long paymentAccountId,
        String disbursedBy
) {
}
