package com.erp.business.finance.application.loan.dto;

import com.erp.business.finance.domain.loan.LoanScheduleLine;

import java.util.List;

public record LoanDetailResponse(
        LoanResponse loan,
        List<LoanScheduleLine> schedule,
        List<LoanRateHistoryResponse> rateHistory,
        List<LoanPaymentResponse> payments
) {
}

