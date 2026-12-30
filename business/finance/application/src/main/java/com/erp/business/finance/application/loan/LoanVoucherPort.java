package com.erp.business.finance.application.loan;

import com.erp.business.finance.domain.loan.Loan;
import com.erp.business.finance.domain.loan.LoanPayment;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Optional;

/**
 * Application port for posting balanced GL disbursement, repayment, interest-capitalization,
 * reversal, and year-end accrual/reversal vouchers.
 */
public interface LoanVoucherPort {

    record YearEndVoucherResult(Long accrualVoucherId, Long reversalVoucherId) {}

    Optional<Long> postDisbursementVoucher(Loan loan, Long bankAccountId, String actor);

    Optional<Long> postPaymentVoucher(Loan loan, LoanPayment payment, String actor);

    Optional<Long> postPaymentReversalVoucher(Loan loan, LoanPayment payment, String reason, String actor);

    Optional<YearEndVoucherResult> postYearEndAccrualAndReversal(
            Loan loan,
            Long fiscalYearId,
            String fiscalYearCode,
            LocalDate ashadhEndDate,
            LocalDate reversalDate,
            Long nextFiscalYearId,
            BigDecimal accruedAmount,
            String actor
    );
}
