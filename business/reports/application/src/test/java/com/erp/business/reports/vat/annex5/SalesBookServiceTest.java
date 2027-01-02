package com.erp.business.reports.vat.annex5;

import com.erp.platform.business.context.BusinessContextAccessor;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.jdbc.core.JdbcTemplate;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class SalesBookServiceTest {

    @Mock
    private JdbcTemplate jdbc;

    @InjectMocks
    private SalesBookServiceImpl service;

    @Test
    @DisplayName("Generate Annex 5 combines wholesale and POS sales with correct tax breakdown")
    void generateReport_returnsStatutoryAnnex5() {
        Long tenantId = 1L;
        Long companyId = 10L;
        Long fiscalYearId = 2081L;

        // B2B Wholesale Invoice
        Map<String, Object> wholesaleInv = new HashMap<>();
        wholesaleInv.put("id", 101L);
        wholesaleInv.put("invoice_number", "INV-2081-001");
        wholesaleInv.put("invoice_date", LocalDate.of(2024, 8, 15));
        wholesaleInv.put("invoice_date_np", "2081-04-31");
        wholesaleInv.put("customer_name", "Everest Trading Co.");
        wholesaleInv.put("customer_pan_number", "300111222");
        wholesaleInv.put("taxable_amount", new BigDecimal("100000.00"));
        wholesaleInv.put("exempt_amount", new BigDecimal("10000.00"));
        wholesaleInv.put("zero_rated_amount", BigDecimal.ZERO);
        wholesaleInv.put("vat_amount", new BigDecimal("13000.00"));
        wholesaleInv.put("total_amount", new BigDecimal("123000.00"));
        wholesaleInv.put("status", "ISSUED");
        wholesaleInv.put("branch_id", 1L);

        // Retail POS Transaction
        Map<String, Object> posTx = new HashMap<>();
        posTx.put("id", 201L);
        posTx.put("tax_invoice_number", "POS-2081-0050");
        posTx.put("transaction_number", "TX-2081-0050");
        posTx.put("transaction_date", LocalDate.of(2024, 8, 16));
        posTx.put("transaction_date_np", "2081-05-01");
        posTx.put("customer_name", "Walk-in Guest");
        posTx.put("customer_pan_number", null);
        posTx.put("taxable_amount", new BigDecimal("50000.00"));
        posTx.put("exempt_amount", BigDecimal.ZERO);
        posTx.put("zero_rated_amount", BigDecimal.ZERO);
        posTx.put("vat_amount", new BigDecimal("6500.00"));
        posTx.put("total_amount", new BigDecimal("56500.00"));
        posTx.put("status", "COMPLETED");
        posTx.put("branch_id", 1L);

        when(jdbc.queryForList(anyString(), any(Object[].class))).thenAnswer(invocation -> {
            String sql = invocation.getArgument(0, String.class);
            if (sql.contains("FROM companies")) {
                assertThat(sql).contains("WHERE id = ? AND tenant_id = ?").doesNotContain("WHERE company_id = ?");
                return List.of(Map.of("company_name", "Himalayan Tech Pvt Ltd", "pan_number", "600123456"));
            }
            if (sql.contains("FROM company_fiscal_years")) {
                return List.of(Map.of("code", "2081/82"));
            }
            if (sql.contains("FROM pos_transactions")) {
                return List.of(posTx);
            }
            if (sql.contains("FROM sales_invoices")) {
                return List.of(wholesaleInv);
            }
            return List.of();
        });

        Annex5SalesBookResponse response = service.generateReport(tenantId, companyId, fiscalYearId, null);

        assertThat(response).isNotNull();
        assertThat(response.companyName()).isEqualTo("Himalayan Tech Pvt Ltd");
        assertThat(response.companyPan()).isEqualTo("600123456");
        assertThat(response.fiscalYearCode()).isEqualTo("2081/82");
        assertThat(response.totalRecords()).isEqualTo(2);

        // Total Taxable = 100,000 + 50,000 = 150,000
        assertThat(response.totalTaxableAmount()).isEqualByComparingTo("150000.00");
        // Total Exempt = 10,000
        assertThat(response.totalExemptAmount()).isEqualByComparingTo("10000.00");
        // Total VAT = 13,000 + 6,500 = 19,500
        assertThat(response.totalVatAmount()).isEqualByComparingTo("19500.00");
        // Grand Total = 123,000 + 56,500 = 179,500
        assertThat(response.grandTotalAmount()).isEqualByComparingTo("179500.00");

        assertThat(response.entries()).hasSize(2);
        assertThat(response.entries().get(0).source()).isEqualTo("WHOLESALE");
        assertThat(response.entries().get(0).invoiceNumber()).isEqualTo("INV-2081-001");
        assertThat(response.entries().get(1).source()).isEqualTo("POS");
        assertThat(response.entries().get(1).invoiceNumber()).isEqualTo("POS-2081-0050");
    }

    @Test
    @DisplayName("Generate Annex 5 filters by Nepali Month correctly")
    void generateReport_filtersByMonth() {
        Long tenantId = 1L;
        Long companyId = 10L;

        // Invoice in Shrawan (Month 4)
        Map<String, Object> shrawanInv = new HashMap<>();
        shrawanInv.put("id", 101L);
        shrawanInv.put("invoice_number", "INV-SHRAWAN-1");
        shrawanInv.put("invoice_date", LocalDate.of(2024, 7, 20)); // Shrawan
        shrawanInv.put("taxable_amount", new BigDecimal("10000.00"));
        shrawanInv.put("exempt_amount", BigDecimal.ZERO);
        shrawanInv.put("zero_rated_amount", BigDecimal.ZERO);
        shrawanInv.put("vat_amount", new BigDecimal("1300.00"));
        shrawanInv.put("total_amount", new BigDecimal("11300.00"));
        shrawanInv.put("status", "ISSUED");

        // Invoice in Bhadra (Month 5)
        Map<String, Object> bhadraInv = new HashMap<>();
        bhadraInv.put("id", 102L);
        bhadraInv.put("invoice_number", "INV-BHADRA-1");
        bhadraInv.put("invoice_date", LocalDate.of(2024, 8, 25)); // Bhadra
        bhadraInv.put("taxable_amount", new BigDecimal("20000.00"));
        bhadraInv.put("exempt_amount", BigDecimal.ZERO);
        bhadraInv.put("zero_rated_amount", BigDecimal.ZERO);
        bhadraInv.put("vat_amount", new BigDecimal("2600.00"));
        bhadraInv.put("total_amount", new BigDecimal("22600.00"));
        bhadraInv.put("status", "ISSUED");

        when(jdbc.queryForList(anyString(), any(Object[].class))).thenAnswer(invocation -> {
            String sql = invocation.getArgument(0, String.class);
            if (sql.contains("FROM pos_transactions")) {
                return List.of();
            }
            if (sql.contains("FROM sales_invoices")) {
                return List.of(shrawanInv, bhadraInv);
            }
            return List.of();
        });

        // Filter for Bhadra (Month 5)
        Annex5SalesBookResponse response = service.generateReport(tenantId, companyId, null, 5);
        assertThat(response.entries()).hasSize(1);
        assertThat(response.entries().get(0).invoiceNumber()).isEqualTo("INV-BHADRA-1");
        assertThat(response.totalTaxableAmount()).isEqualByComparingTo("20000.00");
    }

    @Test
    @DisplayName("Poush 2083 Annex 5 combines mixed B2B sales invoice and completed POS sale (including HO null-branch invoice)")
    void generateReport_poush2083CombinesMixedB2bInvoiceAndPosSale() {
        Long tenantId = 1L;
        Long companyId = 10L;
        Long fiscalYearId = 83L;
        Long hoBranchId = 5L;

        // B2B Sales Invoice: SL000001-HO-083/84 (BS 2083-09-17 / AD 2027-01-01)
        Map<String, Object> b2bInv = new HashMap<>();
        b2bInv.put("id", 301L);
        b2bInv.put("invoice_number", "SL000001-HO-083/84");
        b2bInv.put("invoice_date", LocalDate.of(2027, 1, 1));
        b2bInv.put("invoice_date_np", "2083-09-17");
        b2bInv.put("customer_name", "Sagarmatha Mart Pvt. Ltd.");
        b2bInv.put("customer_pan_number", "600987654");
        b2bInv.put("taxable_amount", new BigDecimal("750.00"));
        b2bInv.put("exempt_amount", new BigDecimal("2400.00"));
        b2bInv.put("zero_rated_amount", BigDecimal.ZERO);
        b2bInv.put("vat_amount", new BigDecimal("97.50"));
        b2bInv.put("total_amount", new BigDecimal("3247.50"));
        b2bInv.put("status", "ISSUED");
        b2bInv.put("branch_id", null);

        // POS Sale: POS000001-HO-083/84 (BS 2083-09-18 / AD 2027-01-02)
        Map<String, Object> posSale = new HashMap<>();
        posSale.put("id", 401L);
        posSale.put("tax_invoice_number", "POS000001-HO-083/84");
        posSale.put("transaction_number", "POS000001-HO-083/84");
        posSale.put("transaction_date", LocalDate.of(2027, 1, 2));
        posSale.put("transaction_date_np", "2083-09-18");
        posSale.put("customer_name", "Walk-in Customer");
        posSale.put("customer_pan_number", null);
        posSale.put("taxable_amount", new BigDecimal("300.00"));
        posSale.put("exempt_amount", BigDecimal.ZERO);
        posSale.put("zero_rated_amount", BigDecimal.ZERO);
        posSale.put("vat_amount", new BigDecimal("39.00"));
        posSale.put("total_amount", new BigDecimal("339.00"));
        posSale.put("status", "COMPLETED");
        posSale.put("branch_id", hoBranchId);

        BusinessContextAccessor context = mock(BusinessContextAccessor.class);
        when(context.isHeadOfficeBranch(tenantId, companyId, hoBranchId)).thenReturn(true);
        service.setContext(context);

        when(jdbc.queryForList(anyString(), any(Object[].class))).thenAnswer(invocation -> {
            String sql = invocation.getArgument(0, String.class);
            if (sql.contains("FROM companies")) {
                return List.of(Map.of("company_name", "FMCG & Agro Traders Pvt. Ltd.", "pan_number", "600123456"));
            }
            if (sql.contains("FROM company_fiscal_years")) {
                return List.of(Map.of("code", "2083/84"));
            }
            if (sql.contains("FROM pos_transactions")) {
                return List.of(posSale);
            }
            if (sql.contains("FROM sales_invoices")) {
                assertThat(sql).contains("si.status IN ('ISSUED', 'PARTIALLY_PAID', 'PAID')");
                assertThat(sql).contains("(si.branch_id = ? OR si.branch_id IS NULL)");
                return List.of(b2bInv);
            }
            return List.of();
        });

        Annex5SalesBookResponse response = service.generateReport(tenantId, companyId, fiscalYearId, 9, hoBranchId);

        assertThat(response.totalRecords()).isEqualTo(2);
        assertThat(response.grandTotalAmount()).isEqualByComparingTo("3586.50");
        assertThat(response.totalTaxableAmount()).isEqualByComparingTo("1050.00");
        assertThat(response.totalExemptAmount()).isEqualByComparingTo("2400.00");
        assertThat(response.totalVatAmount()).isEqualByComparingTo("136.50");
        assertThat(response.entries())
                .extracting(Annex5SalesBookResponse.SalesBookRow::invoiceNumber)
                .containsExactly("SL000001-HO-083/84", "POS000001-HO-083/84");
    }
}
