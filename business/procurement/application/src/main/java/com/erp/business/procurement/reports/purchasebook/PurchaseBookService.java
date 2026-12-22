package com.erp.business.procurement.reports.purchasebook;

import org.springframework.data.domain.Pageable;

public interface PurchaseBookService {

    PurchaseBookResponse getPurchaseBook(Long tenantId, Long companyId, Long fiscalYearId,
                                        String startDateNp, String endDateNp, Long supplierId,
                                        Pageable pageable);

    default PurchaseBookResponse getPurchaseBook(Long tenantId, Long companyId, Long fiscalYearId,
                                                 String startDateNp, String endDateNp, Long supplierId,
                                                 Long branchId, boolean includeAllBranches,
                                                 Pageable pageable) {
        return getPurchaseBook(tenantId, companyId, fiscalYearId, startDateNp, endDateNp, supplierId, pageable);
    }

    byte[] exportExcel(Long tenantId, Long companyId, Long fiscalYearId,
                       String startDateNp, String endDateNp, Long supplierId);

    default byte[] exportExcel(Long tenantId, Long companyId, Long fiscalYearId,
                               String startDateNp, String endDateNp, Long supplierId,
                               Long branchId, boolean includeAllBranches) {
        return exportExcel(tenantId, companyId, fiscalYearId, startDateNp, endDateNp, supplierId);
    }

    String exportCsv(Long tenantId, Long companyId, Long fiscalYearId,
                     String startDateNp, String endDateNp, Long supplierId);

    default String exportCsv(Long tenantId, Long companyId, Long fiscalYearId,
                             String startDateNp, String endDateNp, Long supplierId,
                             Long branchId, boolean includeAllBranches) {
        return exportCsv(tenantId, companyId, fiscalYearId, startDateNp, endDateNp, supplierId);
    }
}
