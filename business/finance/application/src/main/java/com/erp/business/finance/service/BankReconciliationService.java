package com.erp.business.finance.service;

import com.erp.business.finance.dto.BankReconciliationLineResponse;
import com.erp.business.finance.dto.BankReconciliationStatementResponse;
import com.erp.business.finance.dto.BatchReconcileRequest;
import com.erp.business.finance.dto.ReconcileLineRequest;

import java.time.LocalDate;
import java.util.List;

public interface BankReconciliationService {

    BankReconciliationStatementResponse getStatement(
            Long tenantId, Long companyId, Long accountId, LocalDate asOfDate, Boolean reconciledFilter);

    BankReconciliationLineResponse reconcileLine(
            Long tenantId, Long companyId, ReconcileLineRequest request, String actor);

    BankReconciliationLineResponse unreconcileLine(
            Long tenantId, Long companyId, Long lineId, String actor);

    List<BankReconciliationLineResponse> batchReconcile(
            Long tenantId, Long companyId, BatchReconcileRequest request, String actor);
}

