package com.erp.business.fuel.application;

import com.erp.business.fuel.domain.FuelMeterShift;
import com.erp.business.fuel.domain.FuelShiftName;
import com.erp.business.fuel.domain.FuelShiftStatus;
import com.erp.business.fuel.dto.FuelDtos.AttendantCashVarianceReportResponse;
import com.erp.business.fuel.dto.FuelDtos.AttendantCashVarianceRowDto;
import com.erp.business.fuel.dto.FuelDtos.AttendantCashVarianceStatus;
import com.erp.business.fuel.dto.FuelDtos.AttendantCashVarianceSummaryDto;
import com.erp.business.fuel.infrastructure.persistence.FuelMeterShiftRepository;
import com.erp.platform.business.context.BusinessContextAccessor;
import com.erp.platform.identity.application.BranchScopeGuard;
import com.erp.platform.identity.application.FiscalYearScopeGuard;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.any;
import static org.mockito.Mockito.anyBoolean;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class FuelReportServiceAttendantVarianceTest {

    @Mock private BusinessContextAccessor businessContext;
    @Mock private BranchScopeGuard branchScopeGuard;
    @Mock private FiscalYearScopeGuard fiscalYearScopeGuard;
    @Mock private FuelMeterShiftRepository shiftRepository;
    @InjectMocks
    private FuelReportService fuelReportService;

    private static final Long TENANT_ID = 1L;
    private static final Long COMPANY_ID = 10L;
    private static final Long HO_BRANCH = 100L;
    private static final Long JNK_BRANCH = 200L;
    private static final Long FY_ID = 500L;
    private static final LocalDate TODAY = LocalDate.of(2026, 12, 20);

    private FuelMeterShift shift(String shiftNumber, LocalDate shiftDate,
                                 FuelShiftName shiftName, Long cashierUserId, String attendantName,
                                 Long branchId, Long fiscalYearId,
                                 BigDecimal totalSalesAmount, BigDecimal totalCashCollected,
                                 BigDecimal totalDigitalCollected, BigDecimal totalCreditAmount,
                                 BigDecimal cashShortOver, String notes) {
        FuelMeterShift s = mock(FuelMeterShift.class);
        when(s.getId()).thenReturn(0L);
        when(s.getShiftNumber()).thenReturn(shiftNumber);
        when(s.getShiftDate()).thenReturn(shiftDate);
        when(s.getShiftName()).thenReturn(shiftName);
        when(s.getCashierUserId()).thenReturn(cashierUserId);
        when(s.getAttendantName()).thenReturn(attendantName);
        when(s.getBranchId()).thenReturn(branchId);
        when(s.getFiscalYearId()).thenReturn(fiscalYearId);
        when(s.getTotalSalesAmount()).thenReturn(totalSalesAmount);
        when(s.getTotalCashCollected()).thenReturn(totalCashCollected);
        when(s.getTotalDigitalCollected()).thenReturn(totalDigitalCollected);
        when(s.getTotalCreditAmount()).thenReturn(totalCreditAmount);
        when(s.getCashShortOver()).thenReturn(cashShortOver);
        when(s.getStatus()).thenReturn(FuelShiftStatus.POSTED);
        when(s.getNotes()).thenReturn(notes);
        return s;
    }

    @Test
    @DisplayName("Classifies SHORT / OVER / BALANCED and computes exact attendant rollups for HO branch")
    void classifiesVarianceAndRollsUpByAttendantHoBranch() {
        Long tenantId = TENANT_ID;
        Long companyId = COMPANY_ID;

        when(businessContext.getTenantId()).thenReturn(tenantId);
        when(businessContext.getCompanyId()).thenReturn(companyId);
        when(branchScopeGuard.resolveAuthorizedReadBranchWithConsolidated(any(), anyBoolean())).thenReturn(HO_BRANCH);
        when(fiscalYearScopeGuard.resolveReadFiscalYearId(any())).thenReturn(FY_ID);

        // Attendant "Ramesh" (cashier 1): balanced shift (sales 10000, cash 10000)
        FuelMeterShift rameshBalanced = shift(
                "SHF-1", TODAY, FuelShiftName.MORNING, 1L, "Ramesh", HO_BRANCH, FY_ID,
                new BigDecimal("10000.00"), new BigDecimal("10000.00"), BigDecimal.ZERO, BigDecimal.ZERO,
                BigDecimal.ZERO, null);

        // Attendant "Suresh" (cashier 2): SHORT shift (sales 20000, cash 15000) => variance -5000
        FuelMeterShift sureshShort = shift(
                "SHF-2", TODAY, FuelShiftName.EVENING, 2L, "Suresh", HO_BRANCH, FY_ID,
                new BigDecimal("20000.00"), new BigDecimal("15000.00"), BigDecimal.ZERO, BigDecimal.ZERO,
                new BigDecimal("-5000.00"), null);

        // Attendant "Suresh" (cashier 2): OVER shift (sales 10000, cash 12000) => variance +2000
        FuelMeterShift sureshOver = shift(
                "SHF-3", TODAY.minusDays(1), FuelShiftName.MORNING, 2L, "Suresh", HO_BRANCH, FY_ID,
                new BigDecimal("10000.00"), new BigDecimal("12000.00"), BigDecimal.ZERO, BigDecimal.ZERO,
                new BigDecimal("2000.00"), null);

        when(shiftRepository.findPostedShiftsForVarianceReport(
                tenantId, companyId, HO_BRANCH, FY_ID, TODAY.minusDays(1), TODAY, null))
                .thenReturn(List.of(rameshBalanced, sureshShort, sureshOver));

        AttendantCashVarianceReportResponse res = fuelReportService.getAttendantCashVarianceReport(
                TODAY.minusDays(1), TODAY, null, null, null, false);

        assertThat(res.shifts()).hasSize(3);
        // SHIFT-1 Ramesh balanced
        AttendantCashVarianceRowDto ramesh = res.shifts().get(0);
        assertThat(ramesh.varianceStatus()).isEqualTo(AttendantCashVarianceStatus.BALANCED);
        assertThat(ramesh.cashVariance()).isZero();
        // SHIFT-2 Suresh short
        AttendantCashVarianceRowDto sureshShortRow = res.shifts().get(1);
        assertThat(sureshShortRow.varianceStatus()).isEqualTo(AttendantCashVarianceStatus.SHORT);
        assertThat(sureshShortRow.cashVariance()).isEqualByComparingTo(new BigDecimal("-5000.00"));
        // SHIFT-3 Suresh over
        AttendantCashVarianceRowDto sureshOverRow = res.shifts().get(2);
        assertThat(sureshOverRow.varianceStatus()).isEqualTo(AttendantCashVarianceStatus.OVER);
        assertThat(sureshOverRow.cashVariance()).isEqualByComparingTo(new BigDecimal("2000.00"));

        // Attendant summaries
        assertThat(res.summaries()).hasSize(2);
        AttendantCashVarianceSummaryDto rameshSummary = res.summaries().stream()
                .filter(s -> "Ramesh".equals(s.attendantName())).findFirst().orElseThrow();
        assertThat(rameshSummary.shiftCount()).isEqualTo(1);
        assertThat(rameshSummary.balancedShiftCount()).isEqualTo(1);
        assertThat(rameshSummary.netVariance()).isZero();

        AttendantCashVarianceSummaryDto sureshSummary = res.summaries().stream()
                .filter(s -> "Suresh".equals(s.attendantName())).findFirst().orElseThrow();
        assertThat(sureshSummary.shiftCount()).isEqualTo(2);
        assertThat(sureshSummary.shortShiftCount()).isEqualTo(1);
        assertThat(sureshSummary.overShiftCount()).isEqualTo(1);
        assertThat(sureshSummary.totalShortAmount()).isEqualByComparingTo(new BigDecimal("5000.00"));
        assertThat(sureshSummary.totalOverAmount()).isEqualByComparingTo(new BigDecimal("2000.00"));
        assertThat(sureshSummary.netVariance()).isEqualByComparingTo(new BigDecimal("-3000.00"));

        // Period totals
        assertThat(res.totals().totalShifts()).isEqualTo(3);
        // expected cash: 10000 + (20000-0) + (10000-0) = 40000
        assertThat(res.totals().totalExpectedCash()).isEqualByComparingTo(new BigDecimal("40000.00"));
        // actual cash: 10000 + 15000 + 12000 = 37000
        assertThat(res.totals().totalActualCash()).isEqualByComparingTo(new BigDecimal("37000.00"));
        // total short: 5000, total over: 2000, net: -3000
        assertThat(res.totals().totalShortAmount()).isEqualByComparingTo(new BigDecimal("5000.00"));
        assertThat(res.totals().totalOverAmount()).isEqualByComparingTo(new BigDecimal("2000.00"));
        assertThat(res.totals().netVariance()).isEqualByComparingTo(new BigDecimal("-3000.00"));
    }

    @Test
    @DisplayName("Branch isolation: only HO branch shifts returned when JNK branch excluded")
    void branchIsolationHoVsJnk() {
        Long tenantId = TENANT_ID;
        Long companyId = COMPANY_ID;

        when(businessContext.getTenantId()).thenReturn(tenantId);
        when(businessContext.getCompanyId()).thenReturn(companyId);
        when(branchScopeGuard.resolveAuthorizedReadBranchWithConsolidated(any(), anyBoolean())).thenReturn(HO_BRANCH);
        when(fiscalYearScopeGuard.resolveReadFiscalYearId(any())).thenReturn(FY_ID);

        FuelMeterShift hoShift = shift(
                "SHF-HO", TODAY, FuelShiftName.MORNING, 1L, "Ramesh", HO_BRANCH, FY_ID,
                new BigDecimal("10000.00"), new BigDecimal("10000.00"), BigDecimal.ZERO, BigDecimal.ZERO,
                BigDecimal.ZERO, null);

        FuelMeterShift jnkShift = shift(
                "SHF-JNK", TODAY, FuelShiftName.MORNING, 2L, "Suresh", JNK_BRANCH, FY_ID,
                new BigDecimal("10000.00"), new BigDecimal("10000.00"), BigDecimal.ZERO, BigDecimal.ZERO,
                BigDecimal.ZERO, null);

        when(shiftRepository.findPostedShiftsForVarianceReport(
                tenantId, companyId, HO_BRANCH, FY_ID, TODAY.minusDays(1), TODAY, null))
                .thenReturn(List.of(hoShift));

        AttendantCashVarianceReportResponse res = fuelReportService.getAttendantCashVarianceReport(
                TODAY.minusDays(1), TODAY, null, null, null, false);

        assertThat(res.shifts()).hasSize(1);
        assertThat(res.shifts().get(0).shiftNumber()).isEqualTo("SHF-HO");
        assertThat(res.totals().totalShifts()).isEqualTo(1);
    }

    @Test
    @DisplayName("Omitting attendantId and branchId (null) does not throw - PostgreSQL-safe nullable predicates")
    void nullableAttendantIdAndBranchIdDoNotThrow() {
        Long tenantId = TENANT_ID;
        Long companyId = COMPANY_ID;

        when(businessContext.getTenantId()).thenReturn(tenantId);
        when(businessContext.getCompanyId()).thenReturn(companyId);
        when(branchScopeGuard.resolveAuthorizedReadBranchWithConsolidated(any(), anyBoolean())).thenReturn(HO_BRANCH);
        when(fiscalYearScopeGuard.resolveReadFiscalYearId(any())).thenReturn(FY_ID);

        FuelMeterShift shift1 = shift(
                "SHF-1", TODAY, FuelShiftName.MORNING, 1L, "Ramesh", HO_BRANCH, FY_ID,
                new BigDecimal("10000.00"), new BigDecimal("10000.00"), BigDecimal.ZERO, BigDecimal.ZERO,
                BigDecimal.ZERO, null);

        when(shiftRepository.findPostedShiftsForVarianceReport(
                tenantId, companyId, HO_BRANCH, FY_ID, TODAY.minusDays(1), TODAY, null))
                .thenReturn(List.of(shift1));

        AttendantCashVarianceReportResponse res = fuelReportService.getAttendantCashVarianceReport(
                TODAY.minusDays(1), TODAY, null, FY_ID, HO_BRANCH, false);

        assertThat(res.shifts()).hasSize(1);
        assertThat(res.totals().totalShifts()).isEqualTo(1);
    }
}
