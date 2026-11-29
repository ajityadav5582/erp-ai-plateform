package com.erp.business.reports.vat.annex7;

public interface DebitNoteRegisterService {

    /**
     * Generates statutory IRD Annex 7 (खरिद फिर्ता खाता) report for the given fiscal year and optional Nepali month.
     */
    Annex7DebitNoteResponse generateReport(Long tenantId, Long companyId, Long fiscalYearId, Integer nepaliMonth);
}

