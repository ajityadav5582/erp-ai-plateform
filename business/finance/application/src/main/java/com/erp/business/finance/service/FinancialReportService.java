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

    TrialBalanceResponse generateTrialBalance(Long tenantId, Long companyId, Long branchId,
                                               Long fiscalYearId, LocalDate asOfDate, boolean consolidated);

    default TrialBalanceResponse generateTrialBalance(Long tenantId, Long companyId, Long branchId, LocalDate asOfDate) {
        return generateTrialBalance(tenantId, companyId, branchId, null, asOfDate, false);
    }

    default TrialBalanceResponse generateTrialBalance(Long tenantId, Long companyId, LocalDate asOfDate) {
        return generateTrialBalance(tenantId, companyId, null, null, asOfDate, false);
    }

    ProfitLossResponse generateProfitAndLoss(Long tenantId, Long companyId, Long branchId,
                                              Long fiscalYearId, LocalDate fromDate, LocalDate toDate,
                                              boolean consolidated);

    default ProfitLossResponse generateProfitAndLoss(Long tenantId, Long companyId, Long branchId,
                                                       LocalDate fromDate, LocalDate toDate) {
        return generateProfitAndLoss(tenantId, companyId, branchId, null, fromDate, toDate, false);
    }

    default ProfitLossResponse generateProfitAndLoss(Long tenantId, Long companyId,
                                                       LocalDate fromDate, LocalDate toDate) {
        return generateProfitAndLoss(tenantId, companyId, null, null, fromDate, toDate, false);
    }

    BalanceSheetResponse generateBalanceSheet(Long tenantId, Long companyId, Long branchId,
                                               Long fiscalYearId, LocalDate asOfDate, boolean consolidated);

    default BalanceSheetResponse generateBalanceSheet(Long tenantId, Long companyId, Long branchId, LocalDate asOfDate) {
        return generateBalanceSheet(tenantId, companyId, branchId, null, asOfDate, false);
    }

    default BalanceSheetResponse generateBalanceSheet(Long tenantId, Long companyId, LocalDate asOfDate) {
        return generateBalanceSheet(tenantId, companyId, null, null, asOfDate, false);
    }

    CashFlowStatementResponse generateCashFlowStatement(Long tenantId, Long companyId, Long branchId,
                                                         Long fiscalYearId, LocalDate fromDate, LocalDate toDate,
                                                         boolean consolidated);

    default CashFlowStatementResponse generateCashFlowStatement(Long tenantId, Long companyId, Long branchId,
                                                                  LocalDate fromDate, LocalDate toDate) {
        return generateCashFlowStatement(tenantId, companyId, branchId, null, fromDate, toDate, false);
    }

    default CashFlowStatementResponse generateCashFlowStatement(Long tenantId, Long companyId,
                                                                  LocalDate fromDate, LocalDate toDate) {
        return generateCashFlowStatement(tenantId, companyId, null, null, fromDate, toDate, false);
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
            Long branchId,
            LocalDate asOfDate
    );

    default ControlAccountReconciliationResponse reconcileControlAccount(
            Long tenantId,
            Long companyId,
            SubledgerType subledgerType,
            LocalDate asOfDate) {
        return reconcileControlAccount(tenantId, companyId, subledgerType, null, asOfDate);
    }
}

