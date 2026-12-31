package com.erp.business.hr.application.service;

import com.erp.business.hr.application.model.AttendanceModels.AttendanceSummaryDto;
import com.erp.business.hr.application.model.EmployeeModels.EmployeeDto;
import com.erp.business.hr.application.model.HrEnums.Gender;
import com.erp.business.hr.application.model.HrEnums.PayrollItemPaymentStatus;
import com.erp.business.hr.application.model.HrEnums.PayrollRunStatus;
import com.erp.business.hr.application.model.PayrollConfigModels.PayrollConfigDto;
import com.erp.business.hr.application.model.PayrollConfigModels.PayrollTaxSlabDto;
import com.erp.business.hr.application.model.PayrollConfigModels.SalaryStructureDto;
import com.erp.business.hr.application.model.PayrollLoanModels.PayrollLoanInstallmentDto;
import com.erp.business.hr.application.model.PayrollRunModels.ApprovePayrollRunRequest;
import com.erp.business.hr.application.model.PayrollRunModels.CreatePayrollRunRequest;
import com.erp.business.hr.application.model.PayrollRunModels.DisbursePayrollRunRequest;
import com.erp.business.hr.application.model.PayrollRunModels.PayrollRunDto;
import com.erp.business.hr.application.model.PayrollRunModels.PayrollRunItemDto;
import com.erp.business.hr.application.port.out.AttendanceSummaryPort;
import com.erp.business.hr.application.port.out.HrEmployeePort;
import com.erp.business.hr.application.port.out.PayrollConfigPort;
import com.erp.business.hr.application.port.out.PayrollLoanPort;
import com.erp.business.hr.application.port.out.PayrollLoanPort.InstallmentDeductionRecord;
import com.erp.business.hr.application.port.out.PayrollRunPort;
import com.erp.business.hr.application.port.out.PayrollRunPort.CalculatedItemCommand;
import com.erp.business.hr.application.port.out.PayrollRunPort.CalculatedLineCommand;
import com.erp.business.hr.domain.exception.HrConflictException;
import com.erp.business.hr.domain.exception.HrResourceNotFoundException;
import com.erp.business.hr.domain.exception.HrValidationException;
import com.erp.business.hr.domain.payroll.PayrollCalculationInput;
import com.erp.business.hr.domain.payroll.PayrollCalculationResult;
import com.erp.business.hr.domain.payroll.PayrollComponentRule;
import com.erp.business.hr.domain.payroll.PayrollLineCalculator;
import com.erp.platform.business.context.BusinessContextAccessor;
import com.erp.platform.hr.domain.tax.TaxCalculationEngine;
import com.erp.platform.hr.domain.tax.TaxCalculationInput;
import com.erp.platform.hr.domain.tax.TaxCalculationResult;
import com.erp.platform.hr.domain.tax.TaxSlabRule;
import com.erp.platform.identity.application.BranchScopeGuard;
import com.erp.platform.identity.domain.CompanyFiscalYear;
import com.erp.platform.identity.infrastructure.persistence.CompanyFiscalYearRepository;
import com.erp.platform.security.annotation.RequiresModule;
import com.erp.platform.security.annotation.RequiresPermission;
import com.erp.platform.shared.event.PayrollApprovedEvent;
import com.erp.platform.shared.event.PayrollDisbursedEvent;
import lombok.RequiredArgsConstructor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

import static com.erp.business.hr.interfaces.security.HrPermissions.MODULE_HR;
import static com.erp.business.hr.interfaces.security.HrPermissions.PAYROLL_APPROVE;
import static com.erp.business.hr.interfaces.security.HrPermissions.PAYROLL_CREATE;
import static com.erp.business.hr.interfaces.security.HrPermissions.PAYROLL_DISBURSE;
import static com.erp.business.hr.interfaces.security.HrPermissions.PAYROLL_VIEW;

@Service
@RequiredArgsConstructor
@RequiresModule(MODULE_HR)
public class PayrollRunService {

    private static final int SCALE = 4;
    private static final BigDecimal ZERO = BigDecimal.ZERO.setScale(SCALE, RoundingMode.HALF_UP);
    private static final BigDecimal MONTHS_TWELVE = BigDecimal.valueOf(12L);

    private final PayrollRunPort runPort;
    private final PayrollConfigService configService;
    private final PayrollConfigPort configPort;
    private final HrEmployeePort employeePort;
    private final AttendanceSummaryPort attendancePort;
    private final PayrollLoanPort loanPort;
    private final CompanyFiscalYearRepository fiscalYearRepository;
    private final BusinessContextAccessor context;
    private final BranchScopeGuard branchScopeGuard;
    private final ApplicationEventPublisher eventPublisher;

    private final TaxCalculationEngine taxEngine = new TaxCalculationEngine();
    private final PayrollLineCalculator lineCalculator = new PayrollLineCalculator();

    @Transactional(readOnly = true)
    @RequiresPermission(PAYROLL_VIEW)
    public List<PayrollRunDto> listRuns(Long requestedBranchId, Integer bsYear, Integer bsMonth, PayrollRunStatus status) {
        Long tenantId = context.getTenantId();
        Long companyId = context.getCompanyId();
        Long branchId = branchScopeGuard.resolveAuthorizedReadBranch(requestedBranchId, true);
        return runPort.listRuns(tenantId, companyId, branchId, bsYear, bsMonth, status);
    }

    @Transactional(readOnly = true)
    @RequiresPermission(PAYROLL_VIEW)
    public PayrollRunDto getRun(Long runId) {
        PayrollRunDto run = loadScopedRun(runId);
        branchScopeGuard.assertEntityBranchAccess(run.branchId());
        return run;
    }

    @Transactional(readOnly = true)
    @RequiresPermission(PAYROLL_VIEW)
    public List<PayrollRunItemDto> getRunItems(Long runId) {
        PayrollRunDto run = loadScopedRun(runId);
        branchScopeGuard.assertEntityBranchAccess(run.branchId());
        return runPort.listRunItems(context.getTenantId(), context.getCompanyId(), runId);
    }

    @Transactional
    @RequiresPermission(PAYROLL_CREATE)
    public PayrollRunDto createDraftRun(CreatePayrollRunRequest request) {
        Long tenantId = context.getTenantId();
        Long companyId = context.getCompanyId();
        Long branchId = request.branchId() != null
                ? branchScopeGuard.resolveWritableBranch(request.branchId())
                : branchScopeGuard.resolveAuthorizedReadBranch(null, true);
        Long fiscalYearId = request.fiscalYearId() != null ? request.fiscalYearId() : context.findFiscalYearId();

        long seq = runPort.countRunsForPeriod(tenantId, companyId, branchId, request.bsYear(), request.bsMonth()) + 1L;
        String branchPart = branchId != null ? "B" + branchId + "-" : "";
        String runNumber = String.format("PR-%s%d-%02d-%03d", branchPart, request.bsYear(), request.bsMonth(), seq);

        return runPort.createDraftRun(
                tenantId, companyId, branchId, fiscalYearId, request.bsYear(), request.bsMonth(), runNumber);
    }

    @Transactional
    @RequiresPermission(PAYROLL_CREATE)
    public PayrollRunDto calculateRun(Long runId, String fiscalYearLabelOverride) {
        Long tenantId = context.getTenantId();
        Long companyId = context.getCompanyId();
        PayrollRunDto run = loadScopedRun(runId);
        branchScopeGuard.assertEntityBranchAccess(run.branchId());
        if (run.status() != PayrollRunStatus.DRAFT && run.status() != PayrollRunStatus.CALCULATED) {
            throw new HrConflictException("Only DRAFT or CALCULATED payroll runs can be calculated; status=" + run.status());
        }

        PayrollConfigDto config = configService.resolveEffectiveConfig(tenantId, companyId, run.branchId());
        List<EmployeeDto> employees = employeePort.findActiveEmployeesForRun(tenantId, companyId, run.branchId());
        if (employees.isEmpty()) {
            throw new HrValidationException("No active employees found for payroll calculation");
        }

        Map<Long, AttendanceSummaryDto> attendanceMap = attendancePort
                .listByPeriod(tenantId, companyId, run.branchId(), run.bsYear(), run.bsMonth())
                .stream()
                .collect(Collectors.toMap(AttendanceSummaryDto::employeeId, Function.identity(), (a, b) -> a));

        Map<Long, SalaryStructureDto> structureMap = configPort.listStructures(tenantId, companyId)
                .stream()
                .collect(Collectors.toMap(SalaryStructureDto::id, Function.identity()));

        String fyLabel = resolveFiscalYearLabel(tenantId, companyId, run.fiscalYearId(), run.bsYear(), run.bsMonth(), fiscalYearLabelOverride);
        Map<String, List<TaxSlabRule>> slabsByMarital = new HashMap<>();

        int remainingMonths = remainingMonthsInFiscalYear(run.bsMonth());
        List<CalculatedItemCommand> itemCommands = new ArrayList<>(employees.size());

        BigDecimal totalGross = ZERO;
        BigDecimal totalDeductions = ZERO;
        BigDecimal totalEmployerSsf = ZERO;
        BigDecimal totalTds = ZERO;
        BigDecimal totalNet = ZERO;

        for (EmployeeDto emp : employees) {
            AttendanceSummaryDto att = attendanceMap.get(emp.id());
            BigDecimal unpaidLeaveDays = att != null ? att.unpaidLeaveDays() : ZERO;
            BigDecimal overtimeHours = att != null ? att.overtimeHours() : ZERO;

            List<PayrollComponentRule> rules = resolveEmployeeRules(emp, structureMap);
            BigDecimal pendingLoanEmi = loanPort
                    .findNextPendingInstallmentForEmployee(tenantId, companyId, emp.id(), run.bsYear(), run.bsMonth())
                    .map(PayrollLoanInstallmentDto::totalEmi)
                    .orElse(ZERO);

            boolean ssfEnabled = config.enableSsf() && (emp.ssfNo() != null && !emp.ssfNo().isBlank() || !config.enableEpf());
            boolean epfEnabled = config.enableEpf();

            // Pass 1: compute taxable monthly gross & statutory fund contributions with 0 tax
            PayrollCalculationResult preTax = lineCalculator.calculate(new PayrollCalculationInput(
                    emp.baseMonthlySalary(),
                    config.standardWorkingDays(),
                    unpaidLeaveDays,
                    overtimeHours,
                    config.overtimeMultiplier(),
                    rules,
                    ssfEnabled,
                    config.ssfEmployeeRate(),
                    config.ssfEmployerRate(),
                    epfEnabled,
                    config.epfEmployeeRate(),
                    config.epfEmployerRate(),
                    ZERO,
                    pendingLoanEmi,
                    ZERO,
                    ZERO,
                    config.roundingMode()
            ));

            String maritalKey = emp.maritalStatus() != null ? emp.maritalStatus().name() : "ALL";
            List<TaxSlabRule> slabs = slabsByMarital.computeIfAbsent(maritalKey,
                    k -> loadSlabRules(tenantId, companyId, fyLabel, k));

            BigDecimal ytdTax = run.fiscalYearId() != null
                    ? runPort.sumYtdTaxPaidForEmployee(tenantId, companyId, run.fiscalYearId(), emp.id(), run.id())
                    : ZERO;

            TaxCalculationResult taxResult = taxEngine.calculate(new TaxCalculationInput(
                    preTax.taxableMonthlyGross().multiply(MONTHS_TWELVE),
                    preTax.ssfEmployee().multiply(MONTHS_TWELVE),
                    preTax.epfEmployee().multiply(MONTHS_TWELVE),
                    preTax.citDeduction().multiply(MONTHS_TWELVE),
                    ZERO,
                    ZERO,
                    ZERO,
                    ZERO,
                    emp.remoteAreaCategory(),
                    emp.gender() == Gender.FEMALE,
                    emp.disabled(),
                    ssfEnabled,
                    config.autoWaiveSstForSsf(),
                    ytdTax,
                    remainingMonths,
                    slabs,
                    config.roundingMode()
            ));

            // Pass 2: compute final payroll item with monthly SST and TDS
            PayrollCalculationResult finalCalc = lineCalculator.calculate(new PayrollCalculationInput(
                    emp.baseMonthlySalary(),
                    config.standardWorkingDays(),
                    unpaidLeaveDays,
                    overtimeHours,
                    config.overtimeMultiplier(),
                    rules,
                    ssfEnabled,
                    config.ssfEmployeeRate(),
                    config.ssfEmployerRate(),
                    epfEnabled,
                    config.epfEmployeeRate(),
                    config.epfEmployerRate(),
                    ZERO,
                    pendingLoanEmi,
                    taxResult.monthlySst(),
                    taxResult.monthlyTds(),
                    config.roundingMode()
            ));

            List<CalculatedLineCommand> lineCommands = finalCalc.lines().stream()
                    .map(l -> new CalculatedLineCommand(l.componentCode(), l.componentName(), l.componentType(), l.amount()))
                    .toList();

            itemCommands.add(new CalculatedItemCommand(
                    emp.branchId(),
                    emp.id(),
                    finalCalc.grossPay(),
                    finalCalc.ssfEmployee(),
                    finalCalc.ssfEmployer(),
                    finalCalc.epfEmployee(),
                    finalCalc.epfEmployer(),
                    finalCalc.citDeduction(),
                    taxResult.annualTaxableIncome(),
                    finalCalc.monthlyTds(),
                    finalCalc.monthlySst(),
                    finalCalc.loanDeduction(),
                    finalCalc.unpaidLeaveDeduction(),
                    finalCalc.overtimePay(),
                    finalCalc.netPay(),
                    lineCommands
            ));

            totalGross = totalGross.add(finalCalc.grossPay());
            totalDeductions = totalDeductions.add(finalCalc.totalDeductions());
            totalEmployerSsf = totalEmployerSsf.add(finalCalc.ssfEmployer());
            totalTds = totalTds.add(finalCalc.monthlyTds()).add(finalCalc.monthlySst());
            totalNet = totalNet.add(finalCalc.netPay());
        }

        return runPort.saveCalculatedItems(
                tenantId,
                companyId,
                runId,
                itemCommands,
                totalGross.setScale(SCALE, RoundingMode.HALF_UP),
                totalDeductions.setScale(SCALE, RoundingMode.HALF_UP),
                totalEmployerSsf.setScale(SCALE, RoundingMode.HALF_UP),
                totalTds.setScale(SCALE, RoundingMode.HALF_UP),
                totalNet.setScale(SCALE, RoundingMode.HALF_UP)
        );
    }

    @Transactional
    @RequiresPermission(PAYROLL_APPROVE)
    public PayrollRunDto approveRun(Long runId, ApprovePayrollRunRequest request) {
        Long tenantId = context.getTenantId();
        Long companyId = context.getCompanyId();
        PayrollRunDto run = loadScopedRun(runId);
        branchScopeGuard.assertEntityBranchAccess(run.branchId());
        if (run.status() != PayrollRunStatus.CALCULATED) {
            throw new HrConflictException("Only CALCULATED payroll runs can be approved; status=" + run.status());
        }

        List<PayrollRunItemDto> items = runPort.listRunItems(tenantId, companyId, runId);
        if (items.isEmpty()) {
            throw new HrValidationException("Cannot approve a payroll run with no calculated items");
        }

        PayrollConfigDto config = configService.resolveEffectiveConfig(tenantId, companyId, run.branchId());

        BigDecimal totalEmployeeSsf = ZERO;
        BigDecimal totalEmployerSsf = ZERO;
        BigDecimal totalEmployeeEpf = ZERO;
        BigDecimal totalEmployerEpf = ZERO;
        BigDecimal totalCit = ZERO;
        BigDecimal totalTdsAndSst = ZERO;
        BigDecimal totalLoanDeduction = ZERO;
        BigDecimal totalGross = ZERO;
        BigDecimal totalNetPay = ZERO;

        List<InstallmentDeductionRecord> loanDeductionsToMark = new ArrayList<>();
        for (PayrollRunItemDto item : items) {
            totalGross = totalGross.add(item.grossPay());
            totalEmployeeSsf = totalEmployeeSsf.add(item.ssfEmployee());
            totalEmployerSsf = totalEmployerSsf.add(item.ssfEmployer());
            totalEmployeeEpf = totalEmployeeEpf.add(item.epfEmployee());
            totalEmployerEpf = totalEmployerEpf.add(item.epfEmployer());
            totalCit = totalCit.add(item.citDeduction());
            totalTdsAndSst = totalTdsAndSst.add(item.monthlyTds()).add(item.monthlySst());
            totalLoanDeduction = totalLoanDeduction.add(item.loanDeduction());
            totalNetPay = totalNetPay.add(item.netPay());

            if (item.loanDeduction().signum() > 0) {
                Optional<PayrollLoanInstallmentDto> pending = loanPort.findNextPendingInstallmentForEmployee(
                        tenantId, companyId, item.employeeId(), run.bsYear(), run.bsMonth());
                pending.ifPresent(inst -> loanDeductionsToMark.add(new InstallmentDeductionRecord(inst.id(), item.id())));
            }
        }

        validateApprovalGlMappings(
                config, totalEmployerSsf, totalEmployeeSsf, totalEmployerEpf, totalEmployeeEpf,
                totalCit, totalTdsAndSst, totalLoanDeduction);

        if (!loanDeductionsToMark.isEmpty()) {
            loanPort.markInstallmentsDeducted(tenantId, companyId, loanDeductionsToMark);
        }

        String accrualJvRef = "PAYROLL-ACCRUAL-" + run.runNumber();
        String actor = context.getUserId() != null ? context.getUserId() : "system";
        PayrollRunDto approved = runPort.markApproved(
                tenantId, companyId, runId, accrualJvRef, actor, Instant.now());

        LocalDate postingDate = request != null && request.postingDate() != null
                ? request.postingDate()
                : LocalDate.now(ZoneId.of("Asia/Kathmandu"));

        eventPublisher.publishEvent(new PayrollApprovedEvent(
                tenantId,
                companyId,
                run.branchId(),
                run.fiscalYearId(),
                run.id(),
                run.runNumber(),
                run.bsYear(),
                run.bsMonth(),
                postingDate,
                totalGross.setScale(SCALE, RoundingMode.HALF_UP),
                totalEmployerSsf.setScale(SCALE, RoundingMode.HALF_UP),
                totalEmployeeSsf.setScale(SCALE, RoundingMode.HALF_UP),
                totalEmployerEpf.setScale(SCALE, RoundingMode.HALF_UP),
                totalEmployeeEpf.setScale(SCALE, RoundingMode.HALF_UP),
                totalCit.setScale(SCALE, RoundingMode.HALF_UP),
                totalTdsAndSst.setScale(SCALE, RoundingMode.HALF_UP),
                totalLoanDeduction.setScale(SCALE, RoundingMode.HALF_UP),
                totalNetPay.setScale(SCALE, RoundingMode.HALF_UP),
                config.salaryExpenseAccountId(),
                config.employerSsfExpenseAccountId(),
                config.salaryPayableAccountId(),
                config.ssfPayableAccountId(),
                config.epfPayableAccountId(),
                config.citPayableAccountId(),
                config.tdsPayableAccountId(),
                config.advanceReceivableAccountId(),
                actor
        ));

        return approved;
    }

    @Transactional
    @RequiresPermission(PAYROLL_DISBURSE)
    public PayrollRunDto disburseRun(Long runId, DisbursePayrollRunRequest request) {
        Long tenantId = context.getTenantId();
        Long companyId = context.getCompanyId();
        PayrollRunDto run = loadScopedRun(runId);
        branchScopeGuard.assertEntityBranchAccess(run.branchId());
        if (run.status() != PayrollRunStatus.APPROVED && run.status() != PayrollRunStatus.DISBURSED) {
            throw new HrConflictException("Only APPROVED (or partially DISBURSED) runs can be disbursed; status=" + run.status());
        }

        PayrollConfigDto config = configService.resolveEffectiveConfig(tenantId, companyId, run.branchId());
        Long paymentAccountId = (request != null && request.paymentAccountId() != null)
                ? request.paymentAccountId()
                : config.defaultPaymentAccountId();
        if (config.salaryPayableAccountId() == null || paymentAccountId == null) {
            throw new HrValidationException(
                    "Salary Payable and Payment GL accounts must be configured before disbursement");
        }

        Set<Long> holdEmployeeIds = request != null && request.holdEmployeeIds() != null
                ? new HashSet<>(request.holdEmployeeIds())
                : Set.of();

        List<PayrollRunItemDto> items = runPort.listRunItems(tenantId, companyId, runId);
        List<Long> paidItemIds = new ArrayList<>();
        List<Long> holdItemIds = new ArrayList<>();
        BigDecimal totalNetPaid = ZERO;
        int alreadyPaidCount = 0;

        for (PayrollRunItemDto item : items) {
            if (item.paymentStatus() == PayrollItemPaymentStatus.PAID) {
                alreadyPaidCount++;
                continue;
            }
            if (holdEmployeeIds.contains(item.employeeId())) {
                holdItemIds.add(item.id());
            } else {
                paidItemIds.add(item.id());
                totalNetPaid = totalNetPaid.add(item.netPay());
            }
        }

        if (paidItemIds.isEmpty() && holdItemIds.isEmpty()) {
            throw new HrConflictException("All employees in payroll run " + run.runNumber() + " are already paid");
        }

        boolean allItemsPaid = (alreadyPaidCount + paidItemIds.size()) == items.size();
        String batchRef;
        if (request != null && request.paymentReference() != null && !request.paymentReference().isBlank()) {
            String rawRef = request.paymentReference().trim();
            batchRef = rawRef.startsWith(run.runNumber()) ? rawRef : run.runNumber() + "-" + rawRef;
        } else {
            batchRef = run.runNumber()
                    + (allItemsPaid && alreadyPaidCount == 0 ? "" : "-BATCH-" + (alreadyPaidCount + paidItemIds.size()));
        }
        String disbJvRef = "PAYROLL-DISB-" + batchRef;
        String paymentMethod = (request != null && request.paymentMethod() != null && !request.paymentMethod().isBlank())
                ? request.paymentMethod().trim().toUpperCase()
                : "BANK_TRANSFER";
        String actor = context.getUserId() != null ? context.getUserId() : "system";
        Instant paidAt = Instant.now();

        PayrollRunDto updated = runPort.applyDisbursementBatch(
                tenantId,
                companyId,
                runId,
                paidItemIds,
                holdItemIds,
                paymentMethod,
                paidAt,
                allItemsPaid,
                totalNetPaid.signum() > 0 ? disbJvRef : run.disbursementJvRef(),
                actor
        );

        if (totalNetPaid.signum() > 0) {
            LocalDate disbursementDate = (request != null && request.disbursementDate() != null)
                    ? request.disbursementDate()
                    : LocalDate.now(ZoneId.of("Asia/Kathmandu"));

            eventPublisher.publishEvent(new PayrollDisbursedEvent(
                    tenantId,
                    companyId,
                    run.branchId(),
                    run.fiscalYearId(),
                    run.id(),
                    run.runNumber(),
                    disbursementDate,
                    totalNetPaid.setScale(SCALE, RoundingMode.HALF_UP),
                    config.salaryPayableAccountId(),
                    paymentAccountId,
                    batchRef,
                    actor
            ));
        }

        return updated;
    }

    private PayrollRunDto loadScopedRun(Long runId) {
        return runPort.findRunById(context.getTenantId(), context.getCompanyId(), runId)
                .orElseThrow(() -> new HrResourceNotFoundException("Payroll run", runId));
    }

    private List<PayrollComponentRule> resolveEmployeeRules(EmployeeDto emp, Map<Long, SalaryStructureDto> structureMap) {
        if (emp.salaryStructureId() == null) {
            return List.of();
        }
        SalaryStructureDto structure = structureMap.get(emp.salaryStructureId());
        if (structure == null || structure.lines() == null) {
            return List.of();
        }
        return structure.lines().stream()
                .map(l -> new PayrollComponentRule(
                        l.componentCode(),
                        l.componentName(),
                        l.componentType(),
                        l.calculationType(),
                        l.value(),
                        l.taxable(),
                        l.ssfBase()
                ))
                .toList();
    }

    private List<TaxSlabRule> loadSlabRules(Long tenantId, Long companyId, String fyLabel, String maritalStatus) {
        List<PayrollTaxSlabDto> slabs = configPort.findTaxSlabs(tenantId, companyId, fyLabel, maritalStatus);
        if (slabs.isEmpty() && !"ALL".equals(maritalStatus)) {
            slabs = configPort.findTaxSlabs(tenantId, companyId, fyLabel, "ALL");
        }
        if (slabs.isEmpty()) {
            throw new HrValidationException("No tax slabs configured for fiscal year " + fyLabel);
        }
        return slabs.stream()
                .map(s -> new TaxSlabRule(s.minAmount(), s.maxAmount(), s.taxRate(), s.sstBand(), s.sortOrder()))
                .toList();
    }

    private String resolveFiscalYearLabel(
            Long tenantId,
            Long companyId,
            Long fiscalYearId,
            int bsYear,
            int bsMonth,
            String override
    ) {
        if (override != null && !override.isBlank()) {
            return override.trim();
        }
        if (fiscalYearId != null) {
            Optional<CompanyFiscalYear> fy = fiscalYearRepository.findByTenantIdAndCompanyIdAndId(tenantId, companyId, fiscalYearId);
            if (fy.isPresent() && fy.get().getCode() != null && !fy.get().getCode().isBlank()) {
                return fy.get().getCode().trim().replace('-', '/');
            }
        }
        int startYear = bsMonth >= 4 ? bsYear : bsYear - 1;
        return startYear + "/" + String.format("%02d", (startYear + 1) % 100);
    }

    private int remainingMonthsInFiscalYear(int bsMonth) {
        int fyMonthIndex = bsMonth >= 4 ? (bsMonth - 3) : (bsMonth + 9);
        return Math.max(1, Math.min(12, 13 - fyMonthIndex));
    }

    private void validateApprovalGlMappings(
            PayrollConfigDto config,
            BigDecimal employerSsf,
            BigDecimal employeeSsf,
            BigDecimal employerEpf,
            BigDecimal employeeEpf,
            BigDecimal cit,
            BigDecimal tds,
            BigDecimal loanDeduction
    ) {
        if (config.salaryExpenseAccountId() == null || config.salaryPayableAccountId() == null) {
            throw new HrValidationException("Salary Expense and Salary Payable GL accounts must be configured");
        }
        if (employerSsf.signum() > 0 && config.employerSsfExpenseAccountId() == null) {
            throw new HrValidationException("Employer SSF Expense GL account must be configured");
        }
        if (employerSsf.add(employeeSsf).signum() > 0 && config.ssfPayableAccountId() == null) {
            throw new HrValidationException("SSF Payable GL account must be configured");
        }
        if (employerEpf.add(employeeEpf).signum() > 0 && config.epfPayableAccountId() == null) {
            throw new HrValidationException("EPF Payable GL account must be configured");
        }
        if (cit.signum() > 0 && config.citPayableAccountId() == null) {
            throw new HrValidationException("CIT Payable GL account must be configured");
        }
        if (tds.signum() > 0 && config.tdsPayableAccountId() == null) {
            throw new HrValidationException("TDS Payable GL account must be configured");
        }
        if (loanDeduction.signum() > 0 && config.advanceReceivableAccountId() == null) {
            throw new HrValidationException("Advance Receivable GL account must be configured");
        }
    }
}
