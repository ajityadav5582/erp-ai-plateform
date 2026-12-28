package com.erp.business.reports.vat.annex10;

import java.util.List;

public interface VatReturnFilingService {

    List<VatReturnFilingResponse> listFiledReturns(Long tenantId, Long companyId, Long fiscalYearId);

    VatReturnFilingResponse recordFiledReturn(Long tenantId, Long companyId, RecordVatReturnRequest request);
}
