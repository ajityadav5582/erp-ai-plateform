package com.erp.business.finance.application.loan.dto;

import com.erp.business.finance.domain.loan.LoanPaymentStatus;
import com.erp.business.finance.domain.loan.LoanPaymentType;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.time.LocalDate;

public record RecordLoanPaymentRequest(
        @NotNull(message = "Payment type is required") LoanPaymentType paymentType,
        @NotNull(message = "Payment date is required") LocalDate paymentDate,
        @DecimalMin(value = "0.00", message = "Principal amount cannot be negative") BigDecimal principalAmount,
        @DecimalMin(value = "0.00", message = "Interest amount cannot be negative") BigDecimal interestAmount,
        @DecimalMin(value = "0.00", message = "Penal charges cannot be negative") BigDecimal penalCharges,
        Long bankAccountId,
        @Size(max = 100) String bankReference
) {
}
