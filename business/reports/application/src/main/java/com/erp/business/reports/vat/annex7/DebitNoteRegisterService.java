package com.erp.business.reports.vat.annex7;

public interface DebitNoteRegisterService {

    /**
     * Generates statutory IRD Annex 7 (खरिद फिर्ता खाता) report for the given fiscal year and optional Nepali month.
     */
    Annex7DebitNoteResponse generateReport(Long tenantId, Long companyId, Long fiscalYearId, Integer nepaliMonth);

    /**
     * Generates the Annex 7 register filtered to a single branch when {@code branchId} is non-null.
     */
    Annex7DebitNoteResponse generateReport(Long tenantId, Long companyId, Long fiscalYearId, Integer nepaliMonth, Long branchId);
}

