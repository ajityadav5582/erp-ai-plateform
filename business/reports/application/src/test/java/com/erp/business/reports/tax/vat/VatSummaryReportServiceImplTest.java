package com.erp.business.reports.tax.vat;

import com.erp.business.reports.export.VatReportExportServiceImpl;
import com.erp.business.reports.vat.annex10.VatReturnServiceImpl;
import com.erp.platform.business.context.BusinessContextAccessor;
import com.erp.platform.common.nepali.date.BsCalendarData;
import com.erp.platform.common.nepali.date.NepaliDate;
import com.erp.platform.identity.application.BranchScopeGuard;
import com.erp.platform.identity.application.FiscalYearScopeGuard;
import com.erp.platform.identity.domain.Company;
import com.erp.platform.identity.domain.CompanyFiscalYear;
import com.erp.platform.identity.domain.FiscalYearType;
import com.erp.platform.identity.infrastructure.persistence.CompanyFiscalYearRepository;
import com.erp.platform.identity.infrastructure.persistence.CompanyRepository;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.JdbcTemplate;

import java.math.BigDecimal;
import java.sql.Date;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class VatSummaryReportServiceImplTest {

    @Mock private JdbcTemplate jdbc;
    @Mock private CompanyRepository companyRepository;
    @Mock private CompanyFiscalYearRepository fiscalYearRepository;
    @Mock private BusinessContextAccessor context;
    @Mock private BranchScopeGuard branchScopeGuard;
    @Mock private FiscalYearScopeGuard fiscalYearScopeGuard;

    private static final Long TENANT_ID = 1L;
    private static final Long COMPANY_ID = 10L;
    private static final Long FY_ID = 203L;

    @Test
    @DisplayName("Buckets boundary AD dates into exact BS months, computes positive/negative net VAT, and ties totals")
    void monthlyBucketingNetVatAndTotalsTieOut() {
        // FY 2083/84: Shrawan 1, 2083 .. Ashadh 31, 2084
        LocalDate shrawanStart = NepaliDate.of(2083, 4, 1).toAdDate();
        LocalDate shrawanEnd = NepaliDate.of(2083, 4, BsCalendarData.daysInMonth(2083, 4)).toAdDate();
        LocalDate bhadraStart = NepaliDate.of(2083, 5, 1).toAdDate();

        Company company = Company.create(TENANT_ID, "CMP-10", "Himalayan Traders");
        org.springframework.test.util.ReflectionTestUtils.setField(company, "panNumber", "301234567");
        when(companyRepository.findById(COMPANY_ID)).thenReturn(Optional.of(company));

        CompanyFiscalYear fy = CompanyFiscalYear.create(
                TENANT_ID, COMPANY_ID, (short) 1,
                "FY 2083/84", "2083/84",
                "2083-04-01", "2084-03-31",
                shrawanStart, NepaliDate.of(2084, 3, BsCalendarData.daysInMonth(2084, 3)).toAdDate(),
                FiscalYearType.NEPALI_BS);
        fy.activate();
        when(fiscalYearRepository.findByTenantIdAndCompanyIdAndId(TENANT_ID, COMPANY_ID, FY_ID))
                .thenReturn(Optional.of(fy));

        // Shrawan boundary dates (first & last AD day of Shrawan) -> Month 4 (payable > 0)
        // Bhadra 1 AD date -> Month 5 (refundable < 0)
        // Cancelled & Draft invoices must be excluded
        List<Map<String, Object>> salesRows = List.of(
                Map.of(
                        "total_amount", new BigDecimal("11300.00"),
                        "taxable_amount", new BigDecimal("10000.00"),
                        "exempt_amount", BigDecimal.ZERO,
                        "zero_rated_amount", BigDecimal.ZERO,
                        "vat_amount", new BigDecimal("1300.00"),
                        "invoice_date", Date.valueOf(shrawanStart),
                        "status", "ISSUED"
                ),
                Map.of(
                        "total_amount", new BigDecimal("2260.00"),
                        "taxable_amount", new BigDecimal("2000.00"),
                        "exempt_amount", BigDecimal.ZERO,
                        "zero_rated_amount", BigDecimal.ZERO,
                        "vat_amount", new BigDecimal("260.00"),
                        "invoice_date", Date.valueOf(shrawanEnd),
                        "status", "PAID"
                ),
                Map.of(
                        "total_amount", new BigDecimal("99999.00"),
                        "taxable_amount", new BigDecimal("88494.69"),
                        "exempt_amount", BigDecimal.ZERO,
                        "zero_rated_amount", BigDecimal.ZERO,
                        "vat_amount", new BigDecimal("11504.31"),
                        "invoice_date", Date.valueOf(shrawanStart),
                        "status", "DRAFT"
                ),
                Map.of(
                        "total_amount", new BigDecimal("5650.00"),
                        "taxable_amount", new BigDecimal("5000.00"),
                        "exempt_amount", BigDecimal.ZERO,
                        "zero_rated_amount", BigDecimal.ZERO,
                        "vat_amount", new BigDecimal("650.00"),
                        "invoice_date", Date.valueOf(bhadraStart),
                        "status", "ISSUED"
                )
        );

        List<Map<String, Object>> posRows = List.of(
                Map.of(
                        "total_amount", new BigDecimal("1130.00"),
                        "taxable_amount", new BigDecimal("1000.00"),
                        "exempt_amount", BigDecimal.ZERO,
                        "zero_rated_amount", BigDecimal.ZERO,
                        "vat_amount", new BigDecimal("130.00"),
                        "transaction_date", Date.valueOf(shrawanEnd),
                        "status", "COMPLETED"
                )
        );

        List<Map<String, Object>> purchaseRows = List.of(
                Map.of(
                        "total_amount", new BigDecimal("4520.00"),
                        "subtotal_amount", new BigDecimal("4000.00"),
                        "tax_amount", new BigDecimal("520.00"),
                        "invoice_date", Date.valueOf(shrawanEnd),
                        "status", "POSTED",
                        "is_import", false
                ),
                Map.of(
                        "total_amount", new BigDecimal("11300.00"),
                        "subtotal_amount", new BigDecimal("10000.00"),
                        "tax_amount", new BigDecimal("1300.00"),
                        "invoice_date", Date.valueOf(bhadraStart),
                        "status", "POSTED",
                        "is_import", false
                ),
                Map.of(
                        "total_amount", new BigDecimal("11300.00"),
                        "subtotal_amount", new BigDecimal("10000.00"),
                        "tax_amount", new BigDecimal("1300.00"),
                        "invoice_date", Date.valueOf(bhadraStart),
                        "status", "CANCELLED",
                        "is_import", false
                )
        );

        when(jdbc.queryForList(anyString(), any(Object[].class))).thenAnswer(inv -> {
            String sql = inv.getArgument(0);
            if (sql.contains("FROM pos_transactions")) return posRows;
            if (sql.contains("FROM sales_invoices")) return salesRows;
            if (sql.contains("FROM purchase_invoices")) return purchaseRows;
            return List.of();
        });

        VatReturnServiceImpl vatReturnService = new VatReturnServiceImpl(jdbc);
        VatSummaryReportServiceImpl summaryService = new VatSummaryReportServiceImpl(
                vatReturnService, companyRepository, fiscalYearRepository);

        // Active FY checked in Bhadra 2083 -> should yield Shrawan 2083 & Bhadra 2083 (2 months)
        LocalDate asOfBhadra = NepaliDate.of(2083, 5, 10).toAdDate();
        VatSummaryReportResponse response = summaryService.getMonthlySummary(
                TENANT_ID, COMPANY_ID, FY_ID, null, asOfBhadra);

        assertThat(response.companyName()).isEqualTo("Himalayan Traders");
        assertThat(response.panNumber()).isEqualTo("301234567");
        assertThat(response.fiscalYearCode()).isEqualTo("2083/84");
        assertThat(response.months()).hasSize(2);

        VatSummaryReportResponse.VatMonthlySummaryRow shrawan = response.months().get(0);
        assertThat(shrawan.monthBs()).isEqualTo("Shrawan 2083");
        assertThat(shrawan.monthOrder()).isEqualTo(1);
        assertThat(shrawan.startDateAd()).isEqualTo(shrawanStart);
        assertThat(shrawan.endDateAd()).isEqualTo(shrawanEnd);
        // 11300 + 2260 + 1130 (POS) = 14690.00
        assertThat(shrawan.totalSales()).isEqualByComparingTo("14690.00");
        assertThat(shrawan.taxableSales()).isEqualByComparingTo("13000.00");
        assertThat(shrawan.outputVat()).isEqualByComparingTo("1690.00");
        assertThat(shrawan.totalPurchases()).isEqualByComparingTo("4520.00");
        assertThat(shrawan.taxablePurchases()).isEqualByComparingTo("4000.00");
        assertThat(shrawan.inputVat()).isEqualByComparingTo("520.00");
        // 1690 - 520 = +1170.00 payable
        assertThat(shrawan.netVatPayable()).isEqualByComparingTo("1170.00");

        VatSummaryReportResponse.VatMonthlySummaryRow bhadra = response.months().get(1);
        assertThat(bhadra.monthBs()).isEqualTo("Bhadra 2083");
        assertThat(bhadra.monthOrder()).isEqualTo(2);
        assertThat(bhadra.totalSales()).isEqualByComparingTo("5650.00");
        assertThat(bhadra.taxableSales()).isEqualByComparingTo("5000.00");
        assertThat(bhadra.outputVat()).isEqualByComparingTo("650.00");
        assertThat(bhadra.totalPurchases()).isEqualByComparingTo("11300.00");
        assertThat(bhadra.taxablePurchases()).isEqualByComparingTo("10000.00");
        assertThat(bhadra.inputVat()).isEqualByComparingTo("1300.00");
        // 650 - 1300 = -650.00 refundable / credit
        assertThat(bhadra.netVatPayable()).isEqualByComparingTo("-650.00");

        // Totals equal sum of monthly rows
        VatSummaryReportResponse.VatSummaryTotals totals = response.totals();
        assertThat(totals.totalSales()).isEqualByComparingTo(
                shrawan.totalSales().add(bhadra.totalSales()));
        assertThat(totals.taxableSales()).isEqualByComparingTo(
                shrawan.taxableSales().add(bhadra.taxableSales()));
        assertThat(totals.outputVat()).isEqualByComparingTo(
                shrawan.outputVat().add(bhadra.outputVat()));
        assertThat(totals.totalPurchases()).isEqualByComparingTo(
                shrawan.totalPurchases().add(bhadra.totalPurchases()));
        assertThat(totals.taxablePurchases()).isEqualByComparingTo(
                shrawan.taxablePurchases().add(bhadra.taxablePurchases()));
        assertThat(totals.inputVat()).isEqualByComparingTo(
                shrawan.inputVat().add(bhadra.inputVat()));
        assertThat(totals.netVatPayable()).isEqualByComparingTo("520.00");

        // Excel export produces valid workbook bytes
        byte[] xlsx = new VatReportExportServiceImpl().exportVatSummaryExcel(response);
        assertThat(xlsx).isNotEmpty();
    }

    @Test
    @DisplayName("Branch filtering scopes both sales and purchases SQL queries and controller respects branch scope")
    void branchFilteringScopesSalesAndPurchases() {
        Long branchId = 7L;
        when(jdbc.queryForList(anyString(), any(Object[].class))).thenReturn(List.of());

        CompanyFiscalYear closedFy = CompanyFiscalYear.create(
                TENANT_ID, COMPANY_ID, (short) 1,
                "FY 2082/83", "2082/83",
                "2082-04-01", "2083-03-32",
                NepaliDate.of(2082, 4, 1).toAdDate(),
                NepaliDate.of(2083, 3, BsCalendarData.daysInMonth(2083, 3)).toAdDate(),
                FiscalYearType.NEPALI_BS);
        when(fiscalYearRepository.findByTenantIdAndCompanyIdAndId(TENANT_ID, COMPANY_ID, FY_ID))
                .thenReturn(Optional.of(closedFy));

        VatReturnServiceImpl vatReturnService = new VatReturnServiceImpl(jdbc);
        VatSummaryReportServiceImpl summaryService = new VatSummaryReportServiceImpl(
                vatReturnService, companyRepository, fiscalYearRepository);

        VatSummaryReportResponse fullYear = summaryService.getMonthlySummary(
                TENANT_ID, COMPANY_ID, FY_ID, branchId);
        // Inactive/closed FY emits all 12 BS months (Shrawan .. Ashadh)
        assertThat(fullYear.months()).hasSize(12);
        assertThat(fullYear.months().get(0).monthBs()).isEqualTo("Shrawan 2082");
        assertThat(fullYear.months().get(11).monthBs()).isEqualTo("Ashadh 2083");
        assertThat(fullYear.branchId()).isEqualTo(branchId);

        ArgumentCaptor<String> sqlCaptor = ArgumentCaptor.forClass(String.class);
        verify(jdbc, times(5)).queryForList(sqlCaptor.capture(), eq(TENANT_ID), eq(COMPANY_ID), eq(FY_ID), eq(branchId));

        List<String> executedSqls = sqlCaptor.getAllValues();
        assertThat(executedSqls).anyMatch(s -> s.contains("FROM sales_invoices") && s.contains("branch_id = ?"));
        assertThat(executedSqls).anyMatch(s -> s.contains("FROM pos_transactions") && s.contains("pt.branch_id = ?"));
        assertThat(executedSqls).anyMatch(s -> s.contains("FROM sales_returns") && s.contains("branch_id = ?"));
        assertThat(executedSqls).anyMatch(s -> s.contains("FROM purchase_invoices") && s.contains("pi.branch_id = ?"));
        assertThat(executedSqls).anyMatch(s -> s.contains("FROM purchase_returns") && s.contains("branch_id = ?"));

        // Verify controller delegates with resolved branch and FY
        VatSummaryReportService mockService = mock(VatSummaryReportService.class);
        VatSummaryReportController controller = new VatSummaryReportController(
                mockService, new VatReportExportServiceImpl(), context);
        controller.setBranchScopeGuard(branchScopeGuard);
        controller.setFiscalYearScopeGuard(fiscalYearScopeGuard);

        when(context.getTenantId()).thenReturn(TENANT_ID);
        when(context.getCompanyId()).thenReturn(COMPANY_ID);
        when(branchScopeGuard.resolveAuthorizedReadBranchWithConsolidated(branchId, false)).thenReturn(branchId);
        when(fiscalYearScopeGuard.resolveReadFiscalYearId(FY_ID)).thenReturn(FY_ID);
        when(mockService.getMonthlySummary(TENANT_ID, COMPANY_ID, FY_ID, branchId)).thenReturn(fullYear);

        ResponseEntity<VatSummaryReportResponse> resp = controller.getMonthlySummary(FY_ID, branchId, false);
        assertThat(resp.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(resp.getBody()).isSameAs(fullYear);

        ResponseEntity<byte[]> exportResp = controller.exportExcel(FY_ID, branchId, false);
        assertThat(exportResp.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(exportResp.getBody()).isNotEmpty();
    }
}
