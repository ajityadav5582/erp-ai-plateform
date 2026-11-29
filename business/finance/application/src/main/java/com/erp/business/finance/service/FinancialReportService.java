package com.erp.business.finance.service;

import com.erp.business.finance.domain.SubledgerType;
import com.erp.business.finance.dto.ArApAgingReportResponse;
import com.erp.business.finance.dto.BalanceSheetResponse;
import com.erp.business.finance.dto.CashFlowStatementResponse;
import com.erp.business.finance.dto.ControlAccountReconciliationResponse;
import com.erp.business.finance.dto.ProfitLossResponse;
import com.erp.business.finance.dto.TrialBalanceResponse;

import java.time.LocalDate;

public interface FinancialReportService {

    TrialBalanceResponse generateTrialBalance(Long tenantId, Long companyId, Long branchId, LocalDate asOfDate);

    default TrialBalanceResponse generateTrialBalance(Long tenantId, Long companyId, LocalDate asOfDate) {
        return generateTrialBalance(tenantId, companyId, null, asOfDate);
    }

    ProfitLossResponse generateProfitAndLoss(Long tenantId, Long companyId, Long branchId, LocalDate fromDate, LocalDate toDate);

    default ProfitLossResponse generateProfitAndLoss(Long tenantId, Long companyId, LocalDate fromDate, LocalDate toDate) {
        return generateProfitAndLoss(tenantId, companyId, null, fromDate, toDate);
    }

    BalanceSheetResponse generateBalanceSheet(Long tenantId, Long companyId, Long branchId, LocalDate asOfDate);

    default BalanceSheetResponse generateBalanceSheet(Long tenantId, Long companyId, LocalDate asOfDate) {
        return generateBalanceSheet(tenantId, companyId, null, asOfDate);
    }

    CashFlowStatementResponse generateCashFlowStatement(Long tenantId, Long companyId, Long branchId, LocalDate fromDate, LocalDate toDate);

    default CashFlowStatementResponse generateCashFlowStatement(Long tenantId, Long companyId, LocalDate fromDate, LocalDate toDate) {
        return generateCashFlowStatement(tenantId, companyId, null, fromDate, toDate);
    }

    ArApAgingReportResponse generateAgingReport(
            Long tenantId,
            Long companyId,
            SubledgerType subledgerType,
            Long branchId,
            LocalDate asOfDate
    );

    ControlAccountReconciliationResponse reconcileControlAccount(
            Long tenantId,
            Long companyId,
            SubledgerType subledgerType,
            LocalDate asOfDate
    );
}

