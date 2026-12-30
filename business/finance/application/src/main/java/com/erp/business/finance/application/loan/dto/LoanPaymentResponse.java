package com.erp.business.finance.application.loan.dto;

import com.erp.business.finance.domain.loan.LoanPaymentStatus;
import com.erp.business.finance.domain.loan.LoanPaymentType;

import java.math.BigDecimal;
import java.time.LocalDate;

public record LoanPaymentResponse(
        Long id,
        Long loanId,
        String paymentNumber,
        LoanPaymentType paymentType,
        LocalDate paymentDate,
        BigDecimal principalAmount,
        BigDecimal interestAmount,
        BigDecimal penalCharges,
        BigDecimal tdsAmount,
        BigDecimal netAmountPaid,
        Long bankAccountId,
        String bankReference,
        Long voucherId,
        boolean tdsDeposited,
        LoanPaymentStatus status
) {
}
