package com.erp.business.reports.tax.tds;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.jdbc.core.JdbcTemplate;

import java.math.BigDecimal;
import java.sql.Date;
import java.time.LocalDate;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class TdsRegisterServiceTest {

    @Mock
    private JdbcTemplate jdbc;

    @InjectMocks
    private TdsRegisterServiceImpl service;

    @Test
    @DisplayName("Generate TDS Register calculates totals and categorizes sections properly")
    void generateReport_returnsStatutoryTdsRegister() {
        Long tenantId = 1L;
        Long companyId = 1L;
        Long fiscalYearId = 100L;

        // Invoice 1: Rent invoice with 10% TDS
        Map<String, Object> row1 = new HashMap<>();
        row1.put("id", 101L);
        row1.put("invoice_number", "PINV-2081-RENT-01");
        row1.put("invoice_date", Date.valueOf(LocalDate.of(2024, 8, 1)));
        row1.put("supplier_id", 10L);
        row1.put("supplier_code", "SUP-RENT");
        row1.put("supplier_name", "Kathmandu Commercial Complex");
        row1.put("supplier_vat_number", "600111222");
        row1.put("subtotal_amount", new BigDecimal("100000.0000"));
        row1.put("tax_amount", new BigDecimal("13000.0000"));
        row1.put("total_amount", new BigDecimal("113000.0000"));
        row1.put("is_tds_applicable", true);
        row1.put("tds_rate", new BigDecimal("10.00"));
        row1.put("tds_amount", new BigDecimal("10000.0000"));
        row1.put("net_payable_amount", new BigDecimal("103000.0000"));
        row1.put("status", "POSTED");

        // Invoice 2: Consultancy invoice with 15% TDS
        Map<String, Object> row2 = new HashMap<>();
        row2.put("id", 102L);
        row2.put("invoice_number", "PINV-2081-SRV-01");
        row2.put("invoice_date", Date.valueOf(LocalDate.of(2024, 8, 5)));
        row2.put("supplier_id", 20L);
        row2.put("supplier_code", "SUP-CONSULT");
        row2.put("supplier_name", "Nepal Legal & Tax Associates");
        row2.put("supplier_vat_number", "300444555");
        row2.put("subtotal_amount", new BigDecimal("50000.0000"));
        row2.put("tax_amount", new BigDecimal("0.0000"));
        row2.put("total_amount", new BigDecimal("50000.0000"));
        row2.put("is_tds_applicable", true);
        row2.put("tds_rate", new BigDecimal("15.00"));
        row2.put("tds_amount", new BigDecimal("7500.0000"));
        row2.put("net_payable_amount", new BigDecimal("42500.0000"));
        row2.put("status", "POSTED");

        // Invoice 3: Supply of Goods / Contract with 1.5% TDS
        Map<String, Object> row3 = new HashMap<>();
        row3.put("id", 103L);
        row3.put("invoice_number", "PINV-2081-CTR-01");
        row3.put("invoice_date", Date.valueOf(LocalDate.of(2024, 8, 10)));
        row3.put("supplier_id", 30L);
        row3.put("supplier_code", "SUP-GOODS");
        row3.put("supplier_name", "Everest Industrial Supplies");
        row3.put("supplier_vat_number", "601888999");
        row3.put("subtotal_amount", new BigDecimal("200000.0000"));
        row3.put("tax_amount", new BigDecimal("26000.0000"));
        row3.put("total_amount", new BigDecimal("226000.0000"));
        row3.put("is_tds_applicable", true);
        row3.put("tds_rate", new BigDecimal("1.50"));
        row3.put("tds_amount", new BigDecimal("3000.0000"));
        row3.put("net_payable_amount", new BigDecimal("223000.0000"));
        row3.put("status", "POSTED");

        when(jdbc.queryForList(anyString(), any(Object[].class))).thenAnswer(invocation -> {
            String sql = invocation.getArgument(0);
            if (sql.contains("FROM companies")) {
                Map<String, Object> c = new HashMap<>();
                c.put("company_name", "Apex Himalayan Traders Pvt. Ltd.");
                c.put("pan_number", "600123456");
                return List.of(c);
            }
            if (sql.contains("FROM company_fiscal_years")) {
                Map<String, Object> fy = new HashMap<>();
                fy.put("code", "2081/82");
                fy.put("start_date", Date.valueOf(LocalDate.of(2024, 7, 16)));
                fy.put("end_date", Date.valueOf(LocalDate.of(2025, 7, 15)));
                return List.of(fy);
            }
            if (sql.contains("FROM purchase_invoices")) {
                return List.of(row1, row2, row3);
            }
            return List.of();
        });

        TdsRegisterResponse res = service.generateReport(tenantId, companyId, fiscalYearId, null, null, null, null);

        assertThat(res).isNotNull();
        assertThat(res.companyName()).isEqualTo("Apex Himalayan Traders Pvt. Ltd.");
        assertThat(res.companyPan()).isEqualTo("600123456");
        assertThat(res.fiscalYearCode()).isEqualTo("2081/82");
        assertThat(res.totalRecords()).isEqualTo(3);

        // Taxable Base: 100,000 + 50,000 + 200,000 = 350,000.00
        assertThat(res.totalTaxableBaseAmount()).isEqualByComparingTo("350000.00");
        // VAT Amount: 13,000 + 0 + 26,000 = 39,000.00
        assertThat(res.totalVatAmount()).isEqualByComparingTo("39000.00");
        // Gross Amount: 113,000 + 50,000 + 226,000 = 389,000.00
        assertThat(res.totalGrossAmount()).isEqualByComparingTo("389000.00");
        // TDS Withheld: 10,000 + 7,500 + 3,000 = 20,500.00
        assertThat(res.totalTdsWithheld()).isEqualByComparingTo("20500.00");
        // Net Payable: 103,000 + 42,500 + 223,000 = 368,500.00
        assertThat(res.totalNetPayable()).isEqualByComparingTo("368500.00");

        // Section Summaries
        assertThat(res.sectionSummaries()).hasSize(3);
        assertThat(res.sectionSummaries())
                .extracting(TdsRegisterResponse.TdsSectionSummary::section)
                .containsExactlyInAnyOrder("SEC_88_RENT", "SEC_88_CONSULTANCY", "SEC_88_89_CONTRACT");
    }

    @Test
    @DisplayName("Loan interest TDS (LP-1 / Ram yadav / null PAN) returns cleanly under SEC_88_INTEREST and queries companies.id")
    void generateReport_includesPostedLoanInterestTdsWithNullPan() {
        Long tenantId = 1L;
        Long companyId = 3L;
        Long fiscalYearId = 3L;
        Long branchId = 5L;

        Map<String, Object> loanPaymentRow = new HashMap<>();
        loanPaymentRow.put("id", 501L);
        loanPaymentRow.put("payment_number", "LP-1");
        loanPaymentRow.put("payment_date", Date.valueOf(LocalDate.of(2026, 12, 30)));
        loanPaymentRow.put("lender_name", "Ram yadav");
        loanPaymentRow.put("lender_pan", null);
        loanPaymentRow.put("loan_number", "LN-2083-84-000001");
        loanPaymentRow.put("tds_rate", new BigDecimal("15.00"));
        loanPaymentRow.put("interest_amount", new BigDecimal("8125.00"));
        loanPaymentRow.put("tds_amount", new BigDecimal("1218.75"));
        loanPaymentRow.put("net_amount_paid", new BigDecimal("6906.25"));
        loanPaymentRow.put("status", "POSTED");

        when(jdbc.queryForList(anyString(), any(Object[].class))).thenAnswer(invocation -> {
            String sql = invocation.getArgument(0);
            if (sql.contains("FROM companies")) {
                assertThat(sql).contains("WHERE id = ? AND tenant_id = ?");
                assertThat(sql).doesNotContain("WHERE company_id = ?");
                Map<String, Object> c = new HashMap<>();
                c.put("company_name", "Staging Co.");
                c.put("pan_number", "600999888");
                return List.of(c);
            }
            if (sql.contains("FROM company_fiscal_years")) {
                Map<String, Object> fy = new HashMap<>();
                fy.put("code", "2083/84");
                return List.of(fy);
            }
            if (sql.contains("FROM purchase_invoices")) {
                return List.of();
            }
            if (sql.contains("FROM loan_payments lp")) {
                assertThat(sql).contains("lp.tds_amount > 0");
                assertThat(sql).contains("lp.status = 'POSTED'");
                assertThat(sql).contains("COALESCE(lp.fiscal_year_id, l.fiscal_year_id) = ?");
                assertThat(sql).contains("lp.branch_id = ?");
                return List.of(loanPaymentRow);
            }
            return List.of();
        });

        TdsRegisterResponse res = service.generateReport(
                tenantId, companyId, fiscalYearId, null, null, null, null, branchId);

        assertThat(res.companyName()).isEqualTo("Staging Co.");
        assertThat(res.companyPan()).isEqualTo("600999888");
        assertThat(res.fiscalYearCode()).isEqualTo("2083/84");
        assertThat(res.totalRecords()).isEqualTo(1);
        assertThat(res.totalTaxableBaseAmount()).isEqualByComparingTo("8125.00");
        assertThat(res.totalTdsWithheld()).isEqualByComparingTo("1218.75");
        assertThat(res.totalNetPayable()).isEqualByComparingTo("6906.25");

        TdsRegisterResponse.TdsRegisterRow row = res.entries().get(0);
        assertThat(row.invoiceNumber()).isEqualTo("LP-1");
        assertThat(row.supplierCode()).isEqualTo("LN-2083-84-000001");
        assertThat(row.supplierName()).isEqualTo("Ram yadav");
        assertThat(row.supplierPan()).isEqualTo("—");
        assertThat(row.tdsAmount()).isEqualByComparingTo("1218.75");
        assertThat(row.tdsRate()).isEqualByComparingTo("15.00");

        assertThat(res.sectionSummaries()).hasSize(1);
        assertThat(res.sectionSummaries().get(0).section()).isEqualTo("SEC_88_INTEREST");
        assertThat(res.sectionSummaries().get(0).totalTdsAmount()).isEqualByComparingTo("1218.75");
    }

    @Test
    @DisplayName("Excludes CANCELLED loan payments and tds_amount = 0.00 rows in SQL predicates")
    void generateReport_excludesCancelledAndZeroTdsLoanPayments() {
        when(jdbc.queryForList(anyString(), any(Object[].class))).thenAnswer(invocation -> {
            String sql = invocation.getArgument(0);
            if (sql.contains("FROM loan_payments lp")) {
                assertThat(sql).contains("AND lp.tds_amount > 0");
                assertThat(sql).contains("AND lp.status = 'POSTED'");
            }
            return List.of();
        });

        TdsRegisterResponse res = service.generateReport(1L, 3L, 3L, null, null, null, null, 5L);

        assertThat(res.totalRecords()).isZero();
        assertThat(res.totalTdsWithheld()).isEqualByComparingTo("0.00");
        assertThat(res.sectionSummaries()).isEmpty();
    }

    @Test
    @DisplayName("Null optional filters (fromDate, toDate, nepaliMonth) omit null SQL parameters and never throw")
    void generateReport_nullOptionalFiltersDoNotBindNullSqlParams() {
        when(jdbc.queryForList(anyString(), any(Object[].class))).thenReturn(List.of());

        TdsRegisterResponse res = service.generateReport(1L, 3L, 3L, null, null, null, null, null);

        assertThat(res).isNotNull();
        assertThat(res.nepaliMonth()).isNull();
        assertThat(res.nepaliMonthName()).isEqualTo("All Months");
        assertThat(res.fromDate()).isNull();
        assertThat(res.toDate()).isNull();

        ArgumentCaptor<String> sqlCaptor = ArgumentCaptor.forClass(String.class);
        ArgumentCaptor<Object[]> paramsCaptor = ArgumentCaptor.forClass(Object[].class);
        verify(jdbc, atLeastOnce()).queryForList(sqlCaptor.capture(), paramsCaptor.capture());

        for (int i = 0; i < sqlCaptor.getAllValues().size(); i++) {
            String sql = sqlCaptor.getAllValues().get(i);
            Object[] bound = paramsCaptor.getAllValues().get(i);
            assertThat(bound).doesNotContainNull();
            assertThat(sql).doesNotContain("payment_date >=").doesNotContain("payment_date <=");
            assertThat(sql).doesNotContain("invoice_date >=").doesNotContain("invoice_date <=");
        }
    }

    @Test
    @DisplayName("Includes APPROVED/DISBURSED payroll withholdings under SEC_87_SST and SEC_87_SALARY without double-counting gross")
    void generateReport_includesPayrollSalaryTdsAndSst() {
        Map<String, Object> payrollRow = new HashMap<>();
        payrollRow.put("id", 901L);
        payrollRow.put("run_number", "PR-B5-2083-09-001");
        payrollRow.put("bs_year", 2083);
        payrollRow.put("bs_month", 9);
        payrollRow.put("paid_at", null);
        payrollRow.put("disbursed_at", null);
        payrollRow.put("approved_at", Date.valueOf(LocalDate.of(2026, 12, 30)));
        payrollRow.put("run_status", "APPROVED");
        payrollRow.put("employee_code", "EMP-001");
        payrollRow.put("full_name", "Sita Rai");
        payrollRow.put("pan_no", "600111222");
        payrollRow.put("gross_pay", new BigDecimal("80000.0000"));
        payrollRow.put("monthly_sst", new BigDecimal("700.0000"));
        payrollRow.put("monthly_tds", new BigDecimal("2200.0000"));
        payrollRow.put("net_pay", new BigDecimal("68300.0000"));

        when(jdbc.queryForList(anyString(), any(Object[].class))).thenAnswer(invocation -> {
            String sql = invocation.getArgument(0);
            if (sql.contains("FROM companies")) {
                Map<String, Object> c = new HashMap<>();
                c.put("company_name", "Kodbiz Pvt Ltd");
                c.put("pan_number", "609998887");
                return List.of(c);
            }
            if (sql.contains("FROM payroll_run_items pri")) {
                assertThat(sql).contains("pr.status IN ('APPROVED', 'DISBURSED')");
                assertThat(sql).contains("(pri.monthly_tds + pri.monthly_sst) > 0");
                return List.of(payrollRow);
            }
            return List.of();
        });

        TdsRegisterResponse res = service.generateReport(1L, 3L, 3L, 9, null, null, null, 5L);

        assertThat(res.totalRecords()).isEqualTo(2);
        assertThat(res.totalTaxableBaseAmount()).isEqualByComparingTo("80000.00");
        assertThat(res.totalTdsWithheld()).isEqualByComparingTo("2900.00");
        assertThat(res.sectionSummaries())
                .extracting(TdsRegisterResponse.TdsSectionSummary::section)
                .containsExactlyInAnyOrder("SEC_87_SST", "SEC_87_SALARY");
    }
}

