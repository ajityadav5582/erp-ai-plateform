package com.erp.business.reports.vat.annex5;

/**
 * Service for generating Government of Nepal IRD Annex 5 Sales Book (अनुसूची ५ - बिक्री खाता).
 */
public interface SalesBookService {

    Annex5SalesBookResponse generateReport(Long tenantId, Long companyId, Long fiscalYearId, Integer nepaliMonth);

    Annex5SalesBookResponse generateReport(Long tenantId, Long companyId, Long fiscalYearId, Integer nepaliMonth, Long branchId);
}

