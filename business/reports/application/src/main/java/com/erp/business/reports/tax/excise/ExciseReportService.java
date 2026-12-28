package com.erp.business.reports.tax.excise;

public interface ExciseReportService {

    ExciseReturnWorksheetResponse getWorksheet(Long tenantId, Long companyId, Long fiscalYearId,
                                               Integer bsYear, int bsMonth, Long branchId);

    ExciseSalesRegisterResponse getSalesRegister(Long tenantId, Long companyId, Long fiscalYearId,
                                                 Integer bsYear, int bsMonth, Long branchId);

    ExcisePurchaseRegisterResponse getPurchaseRegister(Long tenantId, Long companyId, Long fiscalYearId,
                                                       Integer bsYear, int bsMonth, Long branchId);
}
