package com.erp.business.hr.application.service;

import com.erp.business.hr.application.model.EmployeeModels.EmployeeDto;
import com.erp.business.hr.application.model.HrEnums.LoanInstallmentStatus;
import com.erp.business.hr.application.model.HrEnums.PayrollLoanStatus;
import com.erp.business.hr.application.model.PayrollConfigModels.PayrollConfigDto;
import com.erp.business.hr.application.model.PayrollLoanModels.DisburseLoanRequest;
import com.erp.business.hr.application.model.PayrollLoanModels.PayrollLoanDto;
import com.erp.business.hr.application.model.PayrollLoanModels.PayrollLoanInstallmentDto;
import com.erp.business.hr.application.model.PayrollLoanModels.RequestLoanCommand;
import com.erp.business.hr.application.port.out.HrEmployeePort;
import com.erp.business.hr.application.port.out.PayrollLoanPort;
import com.erp.business.hr.application.port.out.PayrollLoanPort.InstallmentDraft;
import com.erp.business.hr.domain.exception.HrConflictException;
import com.erp.business.hr.domain.exception.HrResourceNotFoundException;
import com.erp.business.hr.domain.exception.HrValidationException;
import com.erp.platform.business.context.BusinessContextAccessor;
import com.erp.platform.identity.application.BranchScopeGuard;
import com.erp.platform.security.annotation.RequiresModule;
import com.erp.platform.security.annotation.RequiresPermission;
import com.erp.platform.shared.event.EmployeeLoanDisbursedEvent;
import lombok.RequiredArgsConstructor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import static com.erp.business.hr.interfaces.security.HrPermissions.MODULE_HR;
import static com.erp.business.hr.interfaces.security.HrPermissions.PAYROLL_APPROVE;
import static com.erp.business.hr.interfaces.security.HrPermissions.PAYROLL_CREATE;
import static com.erp.business.hr.interfaces.security.HrPermissions.PAYROLL_DISBURSE;
import static com.erp.business.hr.interfaces.security.HrPermissions.PAYROLL_VIEW;

@Service
@RequiredArgsConstructor
@RequiresModule(MODULE_HR)
public class PayrollLoanService {

    private static final int SCALE = 4;
    private static final BigDecimal HUNDRED = new BigDecimal("100");
    private static final BigDecimal MONTHS_IN_YEAR = new BigDecimal("12");

    private final PayrollLoanPort loanPort;
    private final HrEmployeePort employeePort;
    private final PayrollConfigService configService;
    private final BusinessContextAccessor context;
    private final BranchScopeGuard branchScopeGuard;
    private final ApplicationEventPublisher eventPublisher;

    @Transactional(readOnly = true)
    @RequiresPermission(PAYROLL_VIEW)
    public List<PayrollLoanDto> listLoans(Long requestedBranchId, Long employeeId, PayrollLoanStatus status) {
        Long tenantId = context.getTenantId();
        Long companyId = context.getCompanyId();
        Long branchId = branchScopeGuard.resolveAuthorizedReadBranch(requestedBranchId, true);
        return loanPort.listLoans(tenantId, companyId, branchId, employeeId, status);
    }

    @Transactional
    @RequiresPermission(PAYROLL_CREATE)
    public PayrollLoanDto requestLoan(RequestLoanCommand command) {
        Long tenantId = context.getTenantId();
        Long companyId = context.getCompanyId();
        EmployeeDto employee = employeePort.findById(tenantId, companyId, command.employeeId())
                .orElseThrow(() -> new HrResourceNotFoundException("Employee", command.employeeId()));
        branchScopeGuard.assertEntityBranchAccess(employee.branchId());

        Long effectiveBranchId = command.branchId() != null
                ? branchScopeGuard.resolveWritableBranch(command.branchId())
                : employee.branchId();

        BigDecimal totalInterest = computeTotalInterest(
                command.principalAmount(), command.interestRate(), command.installmentCount());
        BigDecimal monthlyEmi = command.principalAmount().add(totalInterest)
                .divide(BigDecimal.valueOf(command.installmentCount()), SCALE, RoundingMode.HALF_UP);
        String sourceReference = "HR-LOAN-" + companyId + "-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase();

        return loanPort.createRequestedLoan(tenantId, companyId, effectiveBranchId, command, monthlyEmi, sourceReference);
    }

    @Transactional
    @RequiresPermission(PAYROLL_APPROVE)
    public PayrollLoanDto approveLoan(Long loanId) {
        Long tenantId = context.getTenantId();
        Long companyId = context.getCompanyId();
        PayrollLoanDto loan = loanPort.findById(tenantId, companyId, loanId)
                .orElseThrow(() -> new HrResourceNotFoundException("Payroll loan", loanId));
        branchScopeGuard.assertEntityBranchAccess(loan.branchId());
        if (loan.status() != PayrollLoanStatus.REQUESTED) {
            throw new HrConflictException("Only REQUESTED loans can be approved; current status: " + loan.status());
        }
        return loanPort.markApproved(tenantId, companyId, loanId);
    }

    @Transactional
    @RequiresPermission(PAYROLL_DISBURSE)
    public PayrollLoanDto disburseLoan(Long loanId, DisburseLoanRequest request) {
        Long tenantId = context.getTenantId();
        Long companyId = context.getCompanyId();
        PayrollLoanDto loan = loanPort.findById(tenantId, companyId, loanId)
                .orElseThrow(() -> new HrResourceNotFoundException("Payroll loan", loanId));
        branchScopeGuard.assertEntityBranchAccess(loan.branchId());
        if (loan.status() != PayrollLoanStatus.APPROVED) {
            throw new HrConflictException("Only APPROVED loans can be disbursed; current status: " + loan.status());
        }

        PayrollConfigDto config = configService.resolveEffectiveConfig(tenantId, companyId, loan.branchId());
        Long advanceAccountId = config.advanceReceivableAccountId();
        Long paymentAccountId = request.paymentAccountId() != null
                ? request.paymentAccountId()
                : config.defaultPaymentAccountId();
        if (advanceAccountId == null || paymentAccountId == null) {
            throw new HrValidationException(
                    "Advance Receivable and Payment GL accounts must be configured in Payroll Config before disbursing");
        }

        LocalDate disbursedDate = request.disbursementDate() != null
                ? request.disbursementDate()
                : LocalDate.now(ZoneId.of("Asia/Kathmandu"));
        List<InstallmentDraft> schedule = buildSchedule(loan, request.startBsYear(), request.startBsMonth());
        PayrollLoanDto disbursed = loanPort.markDisbursedAndCreateSchedule(
                tenantId, companyId, loanId, disbursedDate, schedule);

        Long fiscalYearId = context.findFiscalYearId();
        String actor = context.getUserId() != null ? context.getUserId() : "system";
        eventPublisher.publishEvent(new EmployeeLoanDisbursedEvent(
                tenantId,
                companyId,
                loan.branchId(),
                fiscalYearId,
                disbursed.id(),
                disbursed.employeeId(),
                disbursed.sourceReference(),
                disbursedDate,
                disbursed.principalAmount(),
                advanceAccountId,
                paymentAccountId,
                actor
        ));

        return disbursed;
    }

    @Transactional
    @RequiresPermission(PAYROLL_APPROVE)
    public PayrollLoanDto skipInstallment(Long loanId, Long installmentId, String reason) {
        if (reason == null || reason.isBlank()) {
            throw new HrValidationException("Skip reason is required");
        }
        Long tenantId = context.getTenantId();
        Long companyId = context.getCompanyId();
        PayrollLoanDto loan = loanPort.findById(tenantId, companyId, loanId)
                .orElseThrow(() -> new HrResourceNotFoundException("Payroll loan", loanId));
        branchScopeGuard.assertEntityBranchAccess(loan.branchId());
        if (loan.status() != PayrollLoanStatus.DISBURSED) {
            throw new HrConflictException("Installments can only be skipped for DISBURSED loans");
        }
        PayrollLoanInstallmentDto target = loan.installments().stream()
                .filter(inst -> inst.id().equals(installmentId))
                .findFirst()
                .orElseThrow(() -> new HrResourceNotFoundException("Loan installment", installmentId));
        if (target.status() != LoanInstallmentStatus.PENDING) {
            throw new HrConflictException("Only PENDING installments can be skipped");
        }
        return loanPort.skipInstallmentAndExtend(tenantId, companyId, loanId, installmentId, reason.trim());
    }

    private BigDecimal computeTotalInterest(BigDecimal principal, BigDecimal annualRate, int months) {
        if (annualRate == null || annualRate.signum() <= 0) {
            return BigDecimal.ZERO.setScale(SCALE, RoundingMode.HALF_UP);
        }
        return principal
                .multiply(annualRate)
                .multiply(BigDecimal.valueOf(months))
                .divide(HUNDRED.multiply(MONTHS_IN_YEAR), SCALE, RoundingMode.HALF_UP);
    }

    private List<InstallmentDraft> buildSchedule(PayrollLoanDto loan, int startBsYear, int startBsMonth) {
        int count = loan.installmentCount();
        BigDecimal totalPrincipal = loan.principalAmount().setScale(SCALE, RoundingMode.HALF_UP);
        BigDecimal totalInterest = computeTotalInterest(totalPrincipal, loan.interestRate(), count);
        BigDecimal perPrincipal = totalPrincipal.divide(BigDecimal.valueOf(count), SCALE, RoundingMode.HALF_UP);
        BigDecimal perInterest = totalInterest.divide(BigDecimal.valueOf(count), SCALE, RoundingMode.HALF_UP);

        List<InstallmentDraft> schedule = new ArrayList<>(count);
        BigDecimal allocatedPrincipal = BigDecimal.ZERO.setScale(SCALE, RoundingMode.HALF_UP);
        BigDecimal allocatedInterest = BigDecimal.ZERO.setScale(SCALE, RoundingMode.HALF_UP);

        int year = startBsYear;
        int month = startBsMonth;
        for (int i = 1; i <= count; i++) {
            BigDecimal principalPart = (i == count) ? totalPrincipal.subtract(allocatedPrincipal) : perPrincipal;
            BigDecimal interestPart = (i == count) ? totalInterest.subtract(allocatedInterest) : perInterest;
            allocatedPrincipal = allocatedPrincipal.add(principalPart);
            allocatedInterest = allocatedInterest.add(interestPart);

            schedule.add(new InstallmentDraft(
                    i,
                    year,
                    month,
                    principalPart,
                    interestPart,
                    principalPart.add(interestPart).setScale(SCALE, RoundingMode.HALF_UP)
            ));
            month++;
            if (month > 12) {
                month = 1;
                year++;
            }
        }
        return schedule;
    }
}
