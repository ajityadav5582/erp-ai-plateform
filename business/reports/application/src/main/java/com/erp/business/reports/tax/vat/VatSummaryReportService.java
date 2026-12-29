package com.erp.business.reports.tax.vat;

public interface VatSummaryReportService {

    VatSummaryReportResponse getMonthlySummary(Long tenantId, Long companyId, Long fiscalYearId, Long branchId);
}
