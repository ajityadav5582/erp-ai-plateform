package com.erp.business.hr.application.service;

import com.erp.business.hr.application.model.AttendanceModels.AttendanceSummaryDto;
import com.erp.business.hr.application.model.EmployeeModels.EmployeeDto;
import com.erp.business.hr.application.model.HrEnums.AttendanceMode;
import com.erp.business.hr.application.model.HrEnums.EmployeeStatus;
import com.erp.business.hr.application.model.HrEnums.EmploymentType;
import com.erp.business.hr.application.model.HrEnums.Gender;
import com.erp.business.hr.application.model.HrEnums.LoanInstallmentStatus;
import com.erp.business.hr.application.model.HrEnums.MaritalStatus;
import com.erp.business.hr.application.model.HrEnums.PayCycle;
import com.erp.business.hr.application.model.HrEnums.PayrollItemPaymentStatus;
import com.erp.business.hr.application.model.HrEnums.PayrollLoanStatus;
import com.erp.business.hr.application.model.HrEnums.PayrollLoanType;
import com.erp.business.hr.application.model.HrEnums.PayrollRunStatus;
import com.erp.business.hr.application.model.PayrollConfigModels.PayrollConfigDto;
import com.erp.business.hr.application.model.PayrollConfigModels.PayrollTaxSlabDto;
import com.erp.business.hr.application.model.PayrollLoanModels.DisburseLoanRequest;
import com.erp.business.hr.application.model.PayrollLoanModels.PayrollLoanDto;
import com.erp.business.hr.application.model.PayrollLoanModels.PayrollLoanInstallmentDto;
import com.erp.business.hr.application.model.PayrollRunModels.ApprovePayrollRunRequest;
import com.erp.business.hr.application.model.PayrollRunModels.DisbursePayrollRunRequest;
import com.erp.business.hr.application.model.PayrollRunModels.PayrollRunDto;
import com.erp.business.hr.application.model.PayrollRunModels.PayrollRunItemDto;
import com.erp.business.hr.application.port.out.AttendanceSummaryPort;
import com.erp.business.hr.application.port.out.HrEmployeePort;
import com.erp.business.hr.application.port.out.PayrollConfigPort;
import com.erp.business.hr.application.port.out.PayrollLoanPort;
import com.erp.business.hr.application.port.out.PayrollRunPort;
import com.erp.business.hr.application.port.out.PayrollRunPort.CalculatedItemCommand;
import com.erp.business.hr.domain.exception.HrValidationException;
import com.erp.platform.business.context.BusinessContextAccessor;
import com.erp.platform.hr.domain.tax.PayrollRoundingMode;
import com.erp.platform.hr.domain.tax.RemoteAreaCategory;
import com.erp.platform.identity.application.BranchScopeGuard;
import com.erp.platform.identity.infrastructure.persistence.CompanyFiscalYearRepository;
import com.erp.platform.shared.event.EmployeeLoanDisbursedEvent;
import com.erp.platform.shared.event.PayrollApprovedEvent;
import com.erp.platform.shared.event.PayrollDisbursedEvent;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class PayrollApplicationServicesTest {

    @Mock
    private PayrollConfigPort configPort;
    @Mock
    private PayrollRunPort runPort;
    @Mock
    private HrEmployeePort employeePort;
    @Mock
    private AttendanceSummaryPort attendancePort;
    @Mock
    private PayrollLoanPort loanPort;
    @Mock
    private CompanyFiscalYearRepository fiscalYearRepository;
    @Mock
    private BusinessContextAccessor context;
    @Mock
    private BranchScopeGuard branchScopeGuard;
    @Mock
    private ApplicationEventPublisher eventPublisher;

    private PayrollConfigService configService;
    private PayrollLoanService loanService;
    private PayrollRunService runService;

    private final Long tenantId = 1L;
    private final Long companyId = 10L;
    private final Long branchId = 5L;

    @BeforeEach
    void setUp() {
        configService = new PayrollConfigService(configPort, context, branchScopeGuard);
        loanService = new PayrollLoanService(loanPort, employeePort, configService, context, branchScopeGuard, eventPublisher);
        runService = new PayrollRunService(
                runPort, configService, configPort, employeePort, attendancePort,
                loanPort, fiscalYearRepository, context, branchScopeGuard, eventPublisher);

        lenient().when(context.getTenantId()).thenReturn(tenantId);
        lenient().when(context.getCompanyId()).thenReturn(companyId);
        lenient().when(context.getUserId()).thenReturn("hr-user-1");
        lenient().when(context.findFiscalYearId()).thenReturn(3L);
    }

    @Test
    void payrollConfig_branchOverrideFallsBackToCompanyDefault_andAdminCanReadCompanyDefault() {
        PayrollConfigDto companyDefault = configWithAccounts(null, true);
        when(branchScopeGuard.hasAllBranchAccess()).thenReturn(true);
        when(configPort.findCompanyDefaultConfig(tenantId, companyId)).thenReturn(Optional.of(companyDefault));

        PayrollConfigDto resolvedDefault = configService.getConfig(null);
        assertTrue(resolvedDefault.companyDefault());

        PayrollConfigDto branchConfig = configWithAccounts(branchId, false);
        when(configPort.findConfigForBranch(tenantId, companyId, branchId)).thenReturn(Optional.of(branchConfig));
        PayrollConfigDto resolvedBranch = configService.getConfig(branchId);
        assertEquals(branchId, resolvedBranch.branchId());
        verify(branchScopeGuard).assertBranchAccess(tenantId, companyId, branchId);

        when(configPort.findConfigForBranch(tenantId, companyId, 99L)).thenReturn(Optional.empty());
        PayrollConfigDto fallback = configService.getConfig(99L);
        assertTrue(fallback.companyDefault());
    }

    @Test
    void disburseLoan_validatesGlMapping_andPublishesEmployeeLoanDisbursedEvent() {
        PayrollLoanDto approvedLoan = new PayrollLoanDto(
                41L, branchId, 11L, "EMP-001", "Ram Thapa", PayrollLoanType.ADVANCE,
                new BigDecimal("12000.0000"), BigDecimal.ZERO, 3, new BigDecimal("4000.0000"),
                new BigDecimal("12000.0000"), null, null, PayrollLoanStatus.APPROVED, "HR-LOAN-10-ABC", List.of()
        );
        when(loanPort.findById(tenantId, companyId, 41L)).thenReturn(Optional.of(approvedLoan));
        when(configPort.findConfigForBranch(tenantId, companyId, branchId)).thenReturn(Optional.of(
                new PayrollConfigDto(
                        1L, branchId, PayCycle.MONTHLY, AttendanceMode.MANUAL_SUMMARY,
                        true, new BigDecimal("11.00"), new BigDecimal("20.00"), true,
                        false, new BigDecimal("10.00"), new BigDecimal("10.00"), false,
                        26, new BigDecimal("1.50"), PayrollRoundingMode.TWO_DECIMALS,
                        null, null, null, null, null, null, null, null, null, false
                )
        ));

        assertThrows(HrValidationException.class, () ->
                loanService.disburseLoan(41L, new DisburseLoanRequest(LocalDate.of(2026, 12, 30), null, 2083, 9)));

        PayrollConfigDto mappedConfig = configWithAccounts(branchId, false);
        when(configPort.findConfigForBranch(tenantId, companyId, branchId)).thenReturn(Optional.of(mappedConfig));
        PayrollLoanDto disbursedLoan = new PayrollLoanDto(
                41L, branchId, 11L, "EMP-001", "Ram Thapa", PayrollLoanType.ADVANCE,
                new BigDecimal("12000.0000"), BigDecimal.ZERO, 3, new BigDecimal("4000.0000"),
                new BigDecimal("12000.0000"), LocalDate.of(2026, 12, 30), "2083-09-15",
                PayrollLoanStatus.DISBURSED, "HR-LOAN-10-ABC", List.of()
        );
        when(loanPort.markDisbursedAndCreateSchedule(eq(tenantId), eq(companyId), eq(41L), any(), any()))
                .thenReturn(disbursedLoan);

        PayrollLoanDto result = loanService.disburseLoan(
                41L, new DisburseLoanRequest(LocalDate.of(2026, 12, 30), null, 2083, 9));

        assertEquals(PayrollLoanStatus.DISBURSED, result.status());
        ArgumentCaptor<EmployeeLoanDisbursedEvent> captor = ArgumentCaptor.forClass(EmployeeLoanDisbursedEvent.class);
        verify(eventPublisher).publishEvent(captor.capture());
        assertEquals("HR-LOAN-10-ABC", captor.getValue().sourceReference());
        assertEquals(new BigDecimal("12000.0000"), captor.getValue().principalAmount());
    }

    @Test
    @SuppressWarnings("unchecked")
    void calculateApproveAndDisburseRun_computesStatutoryDeductionsAndPublishesBalancedEvents() {
        PayrollRunDto draftRun = new PayrollRunDto(
                77L, branchId, 3L, 2083, 9, "PR-B5-2083-09-001", PayrollRunStatus.DRAFT,
                BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO,
                null, null, null, null, null, null, null, null
        );
        when(runPort.findRunById(tenantId, companyId, 77L)).thenReturn(Optional.of(draftRun));
        when(configPort.findConfigForBranch(tenantId, companyId, branchId))
                .thenReturn(Optional.of(configWithAccounts(branchId, false)));

        EmployeeDto emp = new EmployeeDto(
                11L, branchId, null, "EMP-001", "Sita Rai", "123456789", "SSF-1", null, null,
                MaritalStatus.SINGLE, Gender.FEMALE, false, RemoteAreaCategory.NONE, EmploymentType.FULL_TIME,
                "Finance", "Accountant", null, null, LocalDate.of(2025, 1, 1), "2081-09-17",
                null, null, EmployeeStatus.ACTIVE, null, new BigDecimal("50000.0000")
        );
        when(employeePort.findActiveEmployeesForRun(tenantId, companyId, branchId)).thenReturn(List.of(emp));
        when(attendancePort.listByPeriod(tenantId, companyId, branchId, 2083, 9)).thenReturn(List.of(
                new AttendanceSummaryDto(1L, branchId, 11L, "EMP-001", "Sita Rai", 3L, 2083, 9,
                        new BigDecimal("26"), BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO)
        ));
        when(configPort.listStructures(tenantId, companyId)).thenReturn(List.of());
        when(loanPort.findNextPendingInstallmentForEmployee(tenantId, companyId, 11L, 2083, 9))
                .thenReturn(Optional.of(new PayrollLoanInstallmentDto(
                        501L, 41L, 1, 2083, 9,
                        new BigDecimal("4000.0000"), BigDecimal.ZERO, new BigDecimal("4000.0000"),
                        LoanInstallmentStatus.PENDING, null, null)));
        when(configPort.findTaxSlabs(tenantId, companyId, "2083/84", "SINGLE")).thenReturn(List.of());
        when(configPort.findTaxSlabs(tenantId, companyId, "2083/84", "ALL")).thenReturn(List.of(
                new PayrollTaxSlabDto(1L, true, "2083/84", "ALL", BigDecimal.ZERO, new BigDecimal("1000000"), new BigDecimal("1"), true, 1),
                new PayrollTaxSlabDto(2L, true, "2083/84", "ALL", new BigDecimal("1000000"), new BigDecimal("1500000"), new BigDecimal("10"), false, 2)
        ));
        when(runPort.sumYtdTaxPaidForEmployee(tenantId, companyId, 3L, 11L, 77L)).thenReturn(BigDecimal.ZERO);
        when(runPort.saveCalculatedItems(eq(tenantId), eq(companyId), eq(77L), any(), any(), any(), any(), any(), any()))
                .thenAnswer(inv -> new PayrollRunDto(
                        77L, branchId, 3L, 2083, 9, "PR-B5-2083-09-001", PayrollRunStatus.CALCULATED,
                        inv.getArgument(4), inv.getArgument(5), inv.getArgument(6), inv.getArgument(7), inv.getArgument(8),
                        null, null, null, null, null, null, null, null
                ));

        PayrollRunDto calculated = runService.calculateRun(77L, null);
        assertEquals(PayrollRunStatus.CALCULATED, calculated.status());

        ArgumentCaptor<List<CalculatedItemCommand>> itemsCaptor = ArgumentCaptor.forClass(List.class);
        verify(runPort).saveCalculatedItems(eq(tenantId), eq(companyId), eq(77L), itemsCaptor.capture(), any(), any(), any(), any(), any());
        CalculatedItemCommand item = itemsCaptor.getValue().get(0);
        assertEquals(0, item.grossPay().compareTo(new BigDecimal("50000")));
        assertEquals(0, item.ssfEmployee().compareTo(new BigDecimal("5500")));
        assertEquals(0, item.ssfEmployer().compareTo(new BigDecimal("10000")));
        assertEquals(0, item.monthlySst().compareTo(BigDecimal.ZERO));
        assertEquals(0, item.loanDeduction().compareTo(new BigDecimal("4000")));

        when(runPort.findRunById(tenantId, companyId, 77L)).thenReturn(Optional.of(calculated));
        PayrollRunItemDto storedItem = new PayrollRunItemDto(
                901L, branchId, 77L, 11L, "EMP-001", "Sita Rai",
                item.grossPay(), item.ssfEmployee(), item.ssfEmployer(),
                item.epfEmployee(), item.epfEmployer(), item.citDeduction(),
                item.taxableAnnualIncome(), item.monthlyTds(), item.monthlySst(),
                item.loanDeduction(), item.unpaidLeaveDeduction(), item.overtimePay(),
                item.netPay(), PayrollItemPaymentStatus.PENDING, null, null, List.of()
        );
        when(runPort.listRunItems(tenantId, companyId, 77L)).thenReturn(List.of(storedItem));
        PayrollRunDto approvedRun = new PayrollRunDto(
                77L, branchId, 3L, 2083, 9, "PR-B5-2083-09-001", PayrollRunStatus.APPROVED,
                calculated.totalGross(), calculated.totalDeductions(), calculated.totalEmployerSsf(),
                calculated.totalTds(), calculated.totalNet(),
                "PAYROLL-ACCRUAL-PR-B5-2083-09-001", null, "hr-user-1", Instant.now(), "2083-09-16", null, null, null
        );
        when(runPort.markApproved(eq(tenantId), eq(companyId), eq(77L), eq("PAYROLL-ACCRUAL-PR-B5-2083-09-001"), any(), any()))
                .thenReturn(approvedRun);

        PayrollRunDto afterApprove = runService.approveRun(77L, new ApprovePayrollRunRequest(LocalDate.of(2026, 12, 31)));
        assertEquals(PayrollRunStatus.APPROVED, afterApprove.status());

        ArgumentCaptor<PayrollApprovedEvent> approvedCaptor = ArgumentCaptor.forClass(PayrollApprovedEvent.class);
        verify(eventPublisher).publishEvent(approvedCaptor.capture());
        assertEquals(0, approvedCaptor.getValue().totalLoanDeduction().compareTo(new BigDecimal("4000")));

        when(runPort.findRunById(tenantId, companyId, 77L)).thenReturn(Optional.of(approvedRun));
        when(runPort.applyDisbursementBatch(
                eq(tenantId), eq(companyId), eq(77L), any(), any(), any(), any(), anyBoolean(),
                eq("PAYROLL-DISB-PR-B5-2083-09-001-BANK-01"), any()))
                .thenReturn(new PayrollRunDto(
                        77L, branchId, 3L, 2083, 9, "PR-B5-2083-09-001", PayrollRunStatus.DISBURSED,
                        approvedRun.totalGross(), approvedRun.totalDeductions(), approvedRun.totalEmployerSsf(),
                        approvedRun.totalTds(), approvedRun.totalNet(),
                        approvedRun.accrualJvRef(), "PAYROLL-DISB-PR-B5-2083-09-001-BANK-01",
                        approvedRun.approvedBy(), approvedRun.approvedAt(), approvedRun.approvedDateNp(),
                        "hr-user-1", Instant.now(), "2083-09-16"
                ));

        PayrollRunDto disbursed = runService.disburseRun(77L, new DisbursePayrollRunRequest(
                1005L, "BANK-01", "BANK_TRANSFER", LocalDate.of(2026, 12, 31), List.of()));
        assertEquals(PayrollRunStatus.DISBURSED, disbursed.status());
        assertFalse(disbursed.disbursementJvRef().isBlank());

        ArgumentCaptor<PayrollDisbursedEvent> disbCaptor = ArgumentCaptor.forClass(PayrollDisbursedEvent.class);
        verify(eventPublisher).publishEvent(disbCaptor.capture());
        assertEquals("PR-B5-2083-09-001-BANK-01", disbCaptor.getValue().paymentReference());
    }

    private PayrollConfigDto configWithAccounts(Long scopeBranchId, boolean companyDefault) {
        return new PayrollConfigDto(
                1L, scopeBranchId, PayCycle.MONTHLY, AttendanceMode.MANUAL_SUMMARY,
                true, new BigDecimal("11.00"), new BigDecimal("20.00"), true,
                false, new BigDecimal("10.00"), new BigDecimal("10.00"), false,
                26, new BigDecimal("1.50"), PayrollRoundingMode.TWO_DECIMALS,
                1001L, 1002L, 1003L, 1004L, 1005L, 1006L, 1007L, 1008L, 1009L, companyDefault
        );
    }
}

