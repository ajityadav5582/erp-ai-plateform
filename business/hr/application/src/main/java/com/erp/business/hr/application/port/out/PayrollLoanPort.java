package com.erp.business.hr.application.port.out;

import com.erp.business.hr.application.model.HrEnums.PayrollLoanStatus;
import com.erp.business.hr.application.model.PayrollLoanModels.PayrollLoanDto;
import com.erp.business.hr.application.model.PayrollLoanModels.PayrollLoanInstallmentDto;
import com.erp.business.hr.application.model.PayrollLoanModels.RequestLoanCommand;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

public interface PayrollLoanPort {

    List<PayrollLoanDto> listLoans(Long tenantId, Long companyId, Long branchId, Long employeeId, PayrollLoanStatus status);

    Optional<PayrollLoanDto> findById(Long tenantId, Long companyId, Long loanId);

    Optional<PayrollLoanInstallmentDto> findNextPendingInstallmentForEmployee(
            Long tenantId,
            Long companyId,
            Long employeeId,
            int bsYear,
            int bsMonth
    );

    PayrollLoanDto createRequestedLoan(
            Long tenantId,
            Long companyId,
            Long branchId,
            RequestLoanCommand command,
            BigDecimal monthlyEmi,
            String sourceReference
    );

    PayrollLoanDto markApproved(Long tenantId, Long companyId, Long loanId);

    PayrollLoanDto markDisbursedAndCreateSchedule(
            Long tenantId,
            Long companyId,
            Long loanId,
            LocalDate disbursedDate,
            List<InstallmentDraft> schedule
    );

    PayrollLoanDto skipInstallmentAndExtend(
            Long tenantId,
            Long companyId,
            Long loanId,
            Long installmentId,
            String reason
    );

    void markInstallmentsDeducted(
            Long tenantId,
            Long companyId,
            List<InstallmentDeductionRecord> deductions
    );

    record InstallmentDraft(
            int installmentNo,
            int dueBsYear,
            int dueBsMonth,
            BigDecimal principalPart,
            BigDecimal interestPart,
            BigDecimal totalEmi
    ) {
    }

    record InstallmentDeductionRecord(
            Long installmentId,
            Long payrollRunItemId
    ) {
    }
}
