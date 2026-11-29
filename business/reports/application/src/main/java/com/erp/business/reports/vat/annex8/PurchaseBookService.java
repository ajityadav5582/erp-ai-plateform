package com.erp.business.reports.vat.annex8;

/**
 * Service for generating Government of Nepal IRD Annex 8 Purchase Book (अनुसूची ८ - खरिद खाता).
 */
public interface PurchaseBookService {

    Annex8PurchaseBookResponse generateReport(Long tenantId, Long companyId, Long fiscalYearId, Integer nepaliMonth);

    Annex8PurchaseBookResponse generateReport(Long tenantId, Long companyId, Long fiscalYearId, Integer nepaliMonth, Long branchId);
}

