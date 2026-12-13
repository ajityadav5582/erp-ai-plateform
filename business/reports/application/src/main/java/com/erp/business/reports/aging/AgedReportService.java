package com.erp.business.reports.aging;

import java.time.LocalDate;

public interface AgedReportService {

    AgedReceivablesResponse generateAgedReceivables(Long tenantId, Long companyId, LocalDate asOfDate);

    AgedReceivablesResponse generateAgedReceivables(Long tenantId, Long companyId, LocalDate asOfDate, Long branchId);

    AgedPayablesResponse generateAgedPayables(Long tenantId, Long companyId, LocalDate asOfDate);

    AgedPayablesResponse generateAgedPayables(Long tenantId, Long companyId, LocalDate asOfDate, Long branchId);
}

