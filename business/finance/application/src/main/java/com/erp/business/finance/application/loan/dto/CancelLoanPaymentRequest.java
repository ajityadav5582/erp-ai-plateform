package com.erp.business.finance.application.loan.dto;

import jakarta.validation.constraints.Size;

public record CancelLoanPaymentRequest(
        @Size(max = 300) String reason
) {
}
