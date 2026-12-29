package com.erp.business.reports.vat.annex10;

import java.util.LinkedHashMap;
import java.util.Map;

public interface VatReturnService {
    VatReturnResponse compute(Long tenantId, Long companyId, Long fiscalYearId, int nepaliMonth);

    VatReturnResponse compute(Long tenantId, Long companyId, Long fiscalYearId, int nepaliMonth, Long branchId);

    /**
     * Computes Annex-10 totals for every BS month (1..12) within the given fiscal year.
     * Implementations should prefer single-pass aggregation; default iterates {@link #compute}.
     */
    default Map<Integer, VatReturnResponse> computeFiscalYearMonths(
            Long tenantId, Long companyId, Long fiscalYearId, Long branchId) {
        Map<Integer, VatReturnResponse> byMonth = new LinkedHashMap<>();
        for (int m = 1; m <= 12; m++) {
            byMonth.put(m, compute(tenantId, companyId, fiscalYearId, m, branchId));
        }
        return byMonth;
    }

    byte[] exportPdf(Long tenantId, Long companyId, Long fiscalYearId, int nepaliMonth);
}
