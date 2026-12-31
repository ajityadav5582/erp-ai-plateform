package com.erp.platform.shared.event;

import java.math.BigDecimal;
import java.time.LocalDate;

public record PayrollDisbursedEvent(
        Long tenantId,
        Long companyId,
        Long branchId,
        Long fiscalYearId,
        Long payrollRunId,
        String runNumber,
        LocalDate disbursementDate,
        BigDecimal totalNetPaid,
        Long salaryPayableAccountId,
        Long paymentAccountId,
        String paymentReference,
        String disbursedBy
) {
}
