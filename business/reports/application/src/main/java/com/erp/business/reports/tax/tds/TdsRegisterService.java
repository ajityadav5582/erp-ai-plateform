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
}

