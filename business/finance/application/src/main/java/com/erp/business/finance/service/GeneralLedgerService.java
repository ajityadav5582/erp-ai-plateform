package com.erp.business.finance.service;

import com.erp.business.finance.domain.SubledgerType;
import com.erp.business.finance.dto.GeneralLedgerReportResponse;
import com.erp.business.finance.dto.SubledgerStatementResponse;

import java.time.LocalDate;

public interface GeneralLedgerService {

    GeneralLedgerReportResponse getAccountLedger(
            Long tenantId,
            Long companyId,
            Long accountId,
            Long branchId,
            LocalDate fromDate,
            LocalDate toDate
    );

    default GeneralLedgerReportResponse getAccountLedger(
            Long tenantId,
            Long companyId,
            Long accountId,
            LocalDate fromDate,
            LocalDate toDate
    ) {
        return getAccountLedger(tenantId, companyId, accountId, null, fromDate, toDate);
    }

    SubledgerStatementResponse getSubledgerStatement(
            Long tenantId,
            Long companyId,
            SubledgerType subledgerType,
            Long subledgerId,
            Long accountId,
            Long branchId,
            LocalDate fromDate,
            LocalDate toDate
    );
}

