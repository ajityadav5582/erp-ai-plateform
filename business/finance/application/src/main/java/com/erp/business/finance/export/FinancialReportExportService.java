package com.erp.business.finance.export;

import com.erp.business.finance.dto.BalanceSheetResponse;
import com.erp.business.finance.dto.ProfitLossResponse;
import com.erp.business.finance.dto.TrialBalanceResponse;

public interface FinancialReportExportService {
    byte[] exportTrialBalanceExcel(TrialBalanceResponse data, String companyName, String companyPan);
    byte[] exportTrialBalancePdf(TrialBalanceResponse data, String companyName, String companyPan);

    byte[] exportProfitLossExcel(ProfitLossResponse data, String companyName, String companyPan);
    byte[] exportProfitLossPdf(ProfitLossResponse data, String companyName, String companyPan);

    byte[] exportBalanceSheetExcel(BalanceSheetResponse data, String companyName, String companyPan);
    byte[] exportBalanceSheetPdf(BalanceSheetResponse data, String companyName, String companyPan);
}

