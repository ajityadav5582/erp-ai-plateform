package com.erp.business.reports.tax.tds;

import java.time.LocalDate;

public interface TdsRegisterService {

    TdsRegisterResponse generateReport(
            Long tenantId,
            Long companyId,
            Long fiscalYearId,
            Integer nepaliMonth,
            LocalDate fromDate,
            LocalDate toDate,
            Long supplierId
    );

    /**
     * Generates the TDS register filtered to a single branch when {@code branchId} is non-null.
     */
    TdsRegisterResponse generateReport(
            Long tenantId,
            Long companyId,
            Long fiscalYearId,
            Integer nepaliMonth,
            LocalDate fromDate,
            LocalDate toDate,
            Long supplierId,
            Long branchId
    );
}

