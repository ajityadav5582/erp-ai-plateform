package com.erp.business.hr.application.port.out;

import com.erp.business.hr.application.model.HrEnums.PayrollItemPaymentStatus;
import com.erp.business.hr.application.model.HrEnums.PayrollRunStatus;
import com.erp.business.hr.application.model.PayrollRunModels.PayrollRunDto;
import com.erp.business.hr.application.model.PayrollRunModels.PayrollRunItemDto;
import com.erp.business.hr.domain.payroll.ComponentType;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Optional;

public interface PayrollRunPort {

    List<PayrollRunDto> listRuns(Long tenantId, Long companyId, Long branchId, Integer bsYear, Integer bsMonth, PayrollRunStatus status);

    Optional<PayrollRunDto> findRunById(Long tenantId, Long companyId, Long runId);

    long countRunsForPeriod(Long tenantId, Long companyId, Long branchId, int bsYear, int bsMonth);

    PayrollRunDto createDraftRun(
            Long tenantId,
            Long companyId,
            Long branchId,
            Long fiscalYearId,
            int bsYear,
            int bsMonth,
            String runNumber
    );

    List<PayrollRunItemDto> listRunItems(Long tenantId, Long companyId, Long runId);

    BigDecimal sumYtdTaxPaidForEmployee(
            Long tenantId,
            Long companyId,
            Long fiscalYearId,
            Long employeeId,
            Long excludeRunId
    );

    PayrollRunDto saveCalculatedItems(
            Long tenantId,
            Long companyId,
            Long runId,
            List<CalculatedItemCommand> items,
            BigDecimal totalGross,
            BigDecimal totalDeductions,
            BigDecimal totalEmployerSsf,
            BigDecimal totalTds,
            BigDecimal totalNet
    );

    PayrollRunDto markApproved(
            Long tenantId,
            Long companyId,
            Long runId,
            String accrualJvRef,
            String approvedBy,
            Instant approvedAt
    );

    PayrollRunDto applyDisbursementBatch(
            Long tenantId,
            Long companyId,
            Long runId,
            List<Long> paidItemIds,
            List<Long> holdItemIds,
            String paymentMethod,
            Instant paidAt,
            boolean allItemsPaid,
            String disbursementJvRef,
            String disbursedBy
    );

    record CalculatedLineCommand(
            String componentCode,
            String componentName,
            ComponentType componentType,
            BigDecimal amount
    ) {
    }

    record CalculatedItemCommand(
            Long branchId,
            Long employeeId,
            BigDecimal grossPay,
            BigDecimal ssfEmployee,
            BigDecimal ssfEmployer,
            BigDecimal epfEmployee,
            BigDecimal epfEmployer,
            BigDecimal citDeduction,
            BigDecimal taxableAnnualIncome,
            BigDecimal monthlyTds,
            BigDecimal monthlySst,
            BigDecimal loanDeduction,
            BigDecimal unpaidLeaveDeduction,
            BigDecimal overtimePay,
            BigDecimal netPay,
            List<CalculatedLineCommand> lines
    ) {
    }
}
