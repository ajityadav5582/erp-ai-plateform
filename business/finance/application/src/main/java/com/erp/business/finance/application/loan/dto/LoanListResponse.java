package com.erp.business.finance.application.loan.dto;

import java.util.List;

public record LoanListResponse(
        LoanKpiSummary summary,
        List<LoanResponse> loans
) {
}
