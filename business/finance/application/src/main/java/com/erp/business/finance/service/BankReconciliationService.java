package com.erp.business.finance.service;

import com.erp.business.finance.dto.BankReconciliationLineResponse;
import com.erp.business.finance.dto.BankReconciliationStatementResponse;
import com.erp.business.finance.dto.BatchReconcileRequest;
import com.erp.business.finance.dto.ReconcileLineRequest;

import java.time.LocalDate;
import java.util.List;

public interface BankReconciliationService {

    default BankReconciliationStatementResponse getStatement(
            Long tenantId, Long companyId, Long accountId, LocalDate asOfDate, Boolean reconciledFilter) {
        return getStatement(tenantId, companyId, accountId, asOfDate, reconciledFilter, null, false);
    }

    BankReconciliationStatementResponse getStatement(
            Long tenantId, Long companyId, Long accountId, LocalDate asOfDate, Boolean reconciledFilter,
            Long branchId, boolean includeAllBranches);

    byte[] exportStatementCsv(
            Long tenantId, Long companyId, Long accountId, LocalDate asOfDate, Boolean reconciledFilter,
            Long branchId, boolean includeAllBranches);

    default BankReconciliationLineResponse reconcileLine(
            Long tenantId, Long companyId, ReconcileLineRequest request, String actor) {
        return reconcileLine(tenantId, companyId, request, actor, null, false);
    }

    BankReconciliationLineResponse reconcileLine(
            Long tenantId, Long companyId, ReconcileLineRequest request, String actor,
            Long branchId, boolean includeAllBranches);

    default BankReconciliationLineResponse unreconcileLine(
            Long tenantId, Long companyId, Long lineId, String actor) {
        return unreconcileLine(tenantId, companyId, lineId, actor, null, false);
    }

    BankReconciliationLineResponse unreconcileLine(
            Long tenantId, Long companyId, Long lineId, String actor,
            Long branchId, boolean includeAllBranches);

    default List<BankReconciliationLineResponse> batchReconcile(
            Long tenantId, Long companyId, BatchReconcileRequest request, String actor) {
        return batchReconcile(tenantId, companyId, request, actor, null, false);
    }

    List<BankReconciliationLineResponse> batchReconcile(
            Long tenantId, Long companyId, BatchReconcileRequest request, String actor,
            Long branchId, boolean includeAllBranches);
}

