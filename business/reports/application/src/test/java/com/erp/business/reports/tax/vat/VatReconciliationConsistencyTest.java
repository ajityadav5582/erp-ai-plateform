package com.erp.business.reports.tax.vat;

import com.erp.business.reports.vat.annex10.VatReturnResponse;
import com.erp.business.reports.vat.annex10.VatReturnServiceImpl;
import com.erp.business.reports.vat.annex8.Annex8PurchaseBookResponse;
import com.erp.business.reports.vat.annex8.PurchaseBookServiceImpl;
import com.erp.platform.common.nepali.date.BsCalendarData;
import com.erp.platform.common.nepali.date.NepaliDate;
import com.erp.platform.identity.domain.Company;
import com.erp.platform.identity.domain.CompanyFiscalYear;
import com.erp.platform.identity.domain.FiscalYearType;
import com.erp.platform.identity.infrastructure.persistence.CompanyFiscalYearRepository;
import com.erp.platform.identity.infrastructure.persistence.CompanyRepository;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.jdbc.core.JdbcTemplate;

import java.math.BigDecimal;
import java.sql.Date;
import java.time.LocalDate;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class VatReconciliationConsistencyTest {

    @Mock private JdbcTemplate jdbc;
    @Mock private CompanyRepository companyRepository;
    @Mock private CompanyFiscalYearRepository fiscalYearRepository;

    private static final Long TENANT_ID = 1L;
    private static final Long COMPANY_ID = 3L;
    private static final Long FY_ID = 3L;

    @Test
    @DisplayName("Annex 8, Annex 10, and BS VAT Summary agree identically on Poush 2083 mixed VAT and non-VAT/PAN bills")
    void annex8Annex10AndVatSummaryReconcileIdenticallyForMixedBills() {
        LocalDate fyStart = NepaliDate.of(2083, 4, 1).toAdDate();
        LocalDate fyEnd = NepaliDate.of(2084, 3, BsCalendarData.daysInMonth(2084, 3)).toAdDate();
        LocalDate poushDate = NepaliDate.of(2083, 9, 13).toAdDate();

        Company company = Company.create(TENANT_ID, "CMP-3", "Kodbiz Demo Co");
        org.springframework.test.util.ReflectionTestUtils.setField(company, "panNumber", "600123456");
        when(companyRepository.findById(COMPANY_ID)).thenReturn(Optional.of(company));

        CompanyFiscalYear fy = CompanyFiscalYear.create(
                TENANT_ID, COMPANY_ID, (short) 1,
                "FY 2083/84", "2083/84",
                "2083-04-01", "2084-03-31",
                fyStart, fyEnd, FiscalYearType.NEPALI_BS);
        fy.activate();
        when(fiscalYearRepository.findByTenantIdAndCompanyIdAndId(TENANT_ID, COMPANY_ID, FY_ID))
                .thenReturn(Optional.of(fy));

        // Bill 1: Verified VAT invoice (104,000 + 13,520 = 117,520)
        Map<String, Object> vatBill = new HashMap<>();
        vatBill.put("id", 101L);
        vatBill.put("invoice_number", "VAT-INV-001");
        vatBill.put("invoice_date", Date.valueOf(poushDate));
        vatBill.put("supplier_name", "VAT Supplier Pvt Ltd");
        vatBill.put("supplier_vat_number", "301000111");
        vatBill.put("supplier_pan", "301000111");
        vatBill.put("supplier_vat_registration_status", "VAT_REGISTERED");
        vatBill.put("subtotal_amount", new BigDecimal("104000.00"));
        vatBill.put("tax_amount", new BigDecimal("13520.00"));
        vatBill.put("total_amount", new BigDecimal("117520.00"));
        vatBill.put("status", "POSTED");
        vatBill.put("branch_id", 1L);
        vatBill.put("is_import", false);
        vatBill.put("line_count", 1);
        vatBill.put("verified_line_taxable", new BigDecimal("104000.00"));
        vatBill.put("verified_line_tax", new BigDecimal("13520.00"));

        // Bill 2: Non-VAT / PAN_ONLY / missing PAN bill with stale header tax (90,000 + 11,700 = 101,700)
        Map<String, Object> nonVatBill = new HashMap<>();
        nonVatBill.put("id", 102L);
        nonVatBill.put("invoice_number", "SUP2-INV-001");
        nonVatBill.put("invoice_date", Date.valueOf(poushDate));
        nonVatBill.put("supplier_name", "No-PAN Vendor");
        nonVatBill.put("supplier_vat_number", "");
        nonVatBill.put("supplier_pan", "");
        nonVatBill.put("supplier_vat_registration_status", "PAN_ONLY");
        nonVatBill.put("subtotal_amount", new BigDecimal("90000.00"));
        nonVatBill.put("tax_amount", new BigDecimal("11700.00"));
        nonVatBill.put("total_amount", new BigDecimal("101700.00"));
        nonVatBill.put("status", "POSTED");
        nonVatBill.put("branch_id", 1L);
        nonVatBill.put("is_import", false);
        nonVatBill.put("line_count", 1);
        nonVatBill.put("verified_line_taxable", BigDecimal.ZERO);
        nonVatBill.put("verified_line_tax", BigDecimal.ZERO);

        // Bill 3: 0% non-taxable bill (4,000.00)
        Map<String, Object> zeroTaxBill = new HashMap<>();
        zeroTaxBill.put("id", 103L);
        zeroTaxBill.put("invoice_number", "Sup-inv-00032");
        zeroTaxBill.put("invoice_date", Date.valueOf(poushDate));
        zeroTaxBill.put("supplier_name", "Zero Tax Supplier");
        zeroTaxBill.put("supplier_vat_number", "600111222");
        zeroTaxBill.put("supplier_pan", "600111222");
        zeroTaxBill.put("supplier_vat_registration_status", "VAT_REGISTERED");
        zeroTaxBill.put("subtotal_amount", new BigDecimal("4000.00"));
        zeroTaxBill.put("tax_amount", BigDecimal.ZERO);
        zeroTaxBill.put("total_amount", new BigDecimal("4000.00"));
        zeroTaxBill.put("status", "POSTED");
        zeroTaxBill.put("branch_id", 1L);
        zeroTaxBill.put("is_import", false);
        zeroTaxBill.put("line_count", 1);
        zeroTaxBill.put("verified_line_taxable", BigDecimal.ZERO);
        zeroTaxBill.put("verified_line_tax", BigDecimal.ZERO);

        when(jdbc.queryForList(anyString(), any(Object[].class))).thenAnswer(inv -> {
            String sql = inv.getArgument(0, String.class);
            if (sql.contains("FROM companies")) {
                return List.of(Map.of("company_name", "Kodbiz Demo Co", "pan_number", "600123456"));
            }
            if (sql.contains("FROM company_fiscal_years")) {
                return List.of(Map.of("code", "2083/84"));
            }
            if (sql.contains("FROM purchase_invoices")) {
                return List.of(vatBill, nonVatBill, zeroTaxBill);
            }
            return List.of();
        });

        PurchaseBookServiceImpl annex8Service = new PurchaseBookServiceImpl(jdbc);
        VatReturnServiceImpl annex10Service = new VatReturnServiceImpl(jdbc);
        VatSummaryReportServiceImpl summaryService = new VatSummaryReportServiceImpl(
                annex10Service, companyRepository, fiscalYearRepository);

        Annex8PurchaseBookResponse annex8 = annex8Service.generateReport(TENANT_ID, COMPANY_ID, FY_ID, 9, 1L);
        VatReturnResponse annex10 = annex10Service.compute(TENANT_ID, COMPANY_ID, FY_ID, 9, 1L);
        VatSummaryReportResponse summary = summaryService.getMonthlySummary(
                TENANT_ID, COMPANY_ID, FY_ID, 1L, NepaliDate.of(2083, 9, 20).toAdDate());

        VatSummaryReportResponse.VatMonthlySummaryRow poushRow = summary.months().stream()
                .filter(m -> m.nepaliMonth() == 9)
                .findFirst()
                .orElseThrow();

        // All 3 reports produce exact same totals
        assertThat(annex8.grandTotalAmount()).isEqualByComparingTo("223220.00");
        assertThat(annex10.totalPurchases()).isEqualByComparingTo("223220.00");
        assertThat(poushRow.totalPurchases()).isEqualByComparingTo("223220.00");

        assertThat(annex8.totalTaxableAmount()).isEqualByComparingTo("104000.00");
        assertThat(annex10.totalTaxablePurchases()).isEqualByComparingTo("104000.00");
        assertThat(poushRow.taxablePurchases()).isEqualByComparingTo("104000.00");

        assertThat(annex8.totalVatAmount()).isEqualByComparingTo("13520.00");
        assertThat(annex10.netEligibleInputVat()).isEqualByComparingTo("13520.00");
        assertThat(poushRow.inputVat()).isEqualByComparingTo("13520.00");

        assertThat(annex8.totalExemptAmount()).isEqualByComparingTo("105700.00");
        assertThat(annex10.taxExemptPurchases()).isEqualByComparingTo("105700.00");
        // Exempt + Taxable + Input VAT == Total Purchases
        assertThat(annex10.taxExemptPurchases().add(annex10.totalTaxablePurchases()).add(annex10.netEligibleInputVat()))
                .isEqualByComparingTo("223220.00");
    }

    @Test
    @DisplayName("Includes import taxable base and import VAT identically in Annex 10 combined totals and BS VAT Summary")
    void importPurchasesStayConsistentBetweenAnnex10AndVatSummary() {
        LocalDate fyStart = NepaliDate.of(2083, 4, 1).toAdDate();
        LocalDate fyEnd = NepaliDate.of(2084, 3, BsCalendarData.daysInMonth(2084, 3)).toAdDate();
        LocalDate poushDate = NepaliDate.of(2083, 9, 13).toAdDate();

        Company company = Company.create(TENANT_ID, "CMP-3", "Kodbiz Demo Co");
        when(companyRepository.findById(COMPANY_ID)).thenReturn(Optional.of(company));

        CompanyFiscalYear fy = CompanyFiscalYear.create(
                TENANT_ID, COMPANY_ID, (short) 1,
                "FY 2083/84", "2083/84",
                "2083-04-01", "2084-03-31",
                fyStart, fyEnd, FiscalYearType.NEPALI_BS);
        fy.activate();
        when(fiscalYearRepository.findByTenantIdAndCompanyIdAndId(TENANT_ID, COMPANY_ID, FY_ID))
                .thenReturn(Optional.of(fy));

        Map<String, Object> importBill = new HashMap<>();
        importBill.put("id", 201L);
        importBill.put("invoice_number", "IMP-2083-01");
        importBill.put("invoice_date", Date.valueOf(poushDate));
        importBill.put("supplier_name", "Overseas Co");
        importBill.put("supplier_vat_number", "");
        importBill.put("supplier_pan", "");
        importBill.put("supplier_vat_registration_status", "UNREGISTERED");
        importBill.put("subtotal_amount", new BigDecimal("1000.00"));
        importBill.put("tax_amount", new BigDecimal("260.00"));
        importBill.put("total_amount", new BigDecimal("1760.00"));
        importBill.put("status", "POSTED");
        importBill.put("branch_id", 1L);
        importBill.put("is_import", true);
        importBill.put("line_count", 1);
        importBill.put("verified_line_taxable", new BigDecimal("1000.00"));
        importBill.put("verified_line_tax", new BigDecimal("260.00"));
        importBill.put("import_taxable_base", new BigDecimal("2000.00"));

        when(jdbc.queryForList(anyString(), any(Object[].class))).thenAnswer(inv -> {
            String sql = inv.getArgument(0, String.class);
            if (sql.contains("FROM purchase_invoices")) {
                return List.of(importBill);
            }
            return List.of();
        });

        VatReturnServiceImpl annex10Service = new VatReturnServiceImpl(jdbc);
        VatSummaryReportServiceImpl summaryService = new VatSummaryReportServiceImpl(
                annex10Service, companyRepository, fiscalYearRepository);

        VatReturnResponse annex10 = annex10Service.compute(TENANT_ID, COMPANY_ID, FY_ID, 9, 1L);
        VatSummaryReportResponse summary = summaryService.getMonthlySummary(
                TENANT_ID, COMPANY_ID, FY_ID, 1L, NepaliDate.of(2083, 9, 20).toAdDate());
        VatSummaryReportResponse.VatMonthlySummaryRow poushRow = summary.months().stream()
                .filter(m -> m.nepaliMonth() == 9)
                .findFirst()
                .orElseThrow();

        assertThat(annex10.totalPurchases()).isEqualByComparingTo("1760.00");
        assertThat(poushRow.totalPurchases()).isEqualByComparingTo("1760.00");
        assertThat(annex10.totalTaxablePurchases()).isEqualByComparingTo("2000.00");
        assertThat(poushRow.taxablePurchases()).isEqualByComparingTo("2000.00");
        assertThat(annex10.netEligibleInputVat()).isEqualByComparingTo("260.00");
        assertThat(poushRow.inputVat()).isEqualByComparingTo("260.00");
    }
}
