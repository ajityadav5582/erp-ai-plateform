package com.erp.business.reports.vat.annex9;

public interface CreditNoteRegisterService {

    /**
     * Generates Government of Nepal IRD Annex 9 Credit Note Register (बिक्री फिर्ता खाता).
     *
     * @param tenantId     Tenant scope
     * @param companyId    Company scope
     * @param fiscalYearId Optional fiscal year filter
     * @param nepaliMonth  Optional Nepali calendar month (1=Baisakh ... 12=Chaitra)
     * @return Annex9CreditNoteResponse
     */
    Annex9CreditNoteResponse generateReport(Long tenantId, Long companyId, Long fiscalYearId, Integer nepaliMonth);

    /**
     * Generates the Annex 9 register filtered to a single branch when {@code branchId} is non-null.
     */
    Annex9CreditNoteResponse generateReport(Long tenantId, Long companyId, Long fiscalYearId, Integer nepaliMonth, Long branchId);
}

