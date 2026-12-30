package com.erp.business.reports.vat.annex8;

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
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class PurchaseBookServiceTest {

    @Mock
    private JdbcTemplate jdbc;

    @InjectMocks
    private PurchaseBookServiceImpl service;

    @Test
    @DisplayName("Generate Annex 8 returns correctly formatted statutory purchase register")
    void generateReport_returnsStatutoryAnnex8() {
        Long tenantId = 1L;
        Long companyId = 10L;
        Long fiscalYearId = 2081L;

        // Purchase Invoice 1: Taxable purchase with 13% VAT
        Map<String, Object> pInv1 = new HashMap<>();
        pInv1.put("id", 501L);
        pInv1.put("invoice_number", "PINV-2081-001");
        pInv1.put("invoice_date", LocalDate.of(2024, 8, 10));
        pInv1.put("supplier_name", "National FMCG Distributors");
        pInv1.put("supplier_vat_number", "300111222");
        pInv1.put("subtotal_amount", new BigDecimal("100000.00"));
        pInv1.put("tax_amount", new BigDecimal("13000.00"));
        pInv1.put("total_amount", new BigDecimal("113000.00"));
        pInv1.put("status", "APPROVED");
        pInv1.put("branch_id", 1L);

        // Purchase Invoice 2: Tax-exempt purchase (Fresh Vegetables)
        Map<String, Object> pInv2 = new HashMap<>();
        pInv2.put("id", 502L);
        pInv2.put("invoice_number", "PINV-2081-002");
        pInv2.put("invoice_date", LocalDate.of(2024, 8, 12));
        pInv2.put("supplier_name", "Local Farmers Agro");
        pInv2.put("supplier_vat_number", "600999888");
        pInv2.put("subtotal_amount", new BigDecimal("25000.00"));
        pInv2.put("tax_amount", BigDecimal.ZERO);
        pInv2.put("total_amount", new BigDecimal("25000.00"));
        pInv2.put("status", "APPROVED");
        pInv2.put("branch_id", 1L);

        when(jdbc.queryForList(anyString(), any(Object[].class))).thenAnswer(invocation -> {
            String sql = invocation.getArgument(0, String.class);
            if (sql.contains("FROM companies")) {
                assertThat(sql).contains("WHERE id = ? AND tenant_id = ?").doesNotContain("WHERE company_id = ?");
                return List.of(Map.of("company_name", "Himalayan Tech Pvt Ltd", "pan_number", "600123456"));
            }
            if (sql.contains("FROM company_fiscal_years")) {
                return List.of(Map.of("code", "2081/82"));
            }
            if (sql.contains("FROM purchase_invoices")) {
                return List.of(pInv1, pInv2);
            }
            return List.of();
        });

        Annex8PurchaseBookResponse response = service.generateReport(tenantId, companyId, fiscalYearId, null);

        assertThat(response).isNotNull();
        assertThat(response.companyName()).isEqualTo("Himalayan Tech Pvt Ltd");
        assertThat(response.companyPan()).isEqualTo("600123456");
        assertThat(response.fiscalYearCode()).isEqualTo("2081/82");
        assertThat(response.totalRecords()).isEqualTo(2);

        // Total Taxable = 100,000.00
        assertThat(response.totalTaxableAmount()).isEqualByComparingTo("100000.00");
        // Total Exempt = 25,000.00
        assertThat(response.totalExemptAmount()).isEqualByComparingTo("25000.00");
        // Total VAT = 13,000.00
        assertThat(response.totalVatAmount()).isEqualByComparingTo("13000.00");
        // Grand Total = 113,000 + 25,000 = 138,000.00
        assertThat(response.grandTotalAmount()).isEqualByComparingTo("138000.00");

        assertThat(response.entries()).hasSize(2);
        assertThat(response.entries().get(0).invoiceNumber()).isEqualTo("PINV-2081-001");
        assertThat(response.entries().get(0).supplierName()).isEqualTo("National FMCG Distributors");
        assertThat(response.entries().get(1).invoiceNumber()).isEqualTo("PINV-2081-002");
    }

    @Test
    @DisplayName("Generate Annex 8 filters by Nepali month correctly")
    void generateReport_filtersByMonth() {
        Long tenantId = 1L;
        Long companyId = 10L;

        Map<String, Object> shrawanBill = new HashMap<>();
        shrawanBill.put("id", 501L);
        shrawanBill.put("invoice_number", "BILL-SHRAWAN-1");
        shrawanBill.put("invoice_date", LocalDate.of(2024, 7, 25)); // Shrawan (Month 4)
        shrawanBill.put("subtotal_amount", new BigDecimal("10000.00"));
        shrawanBill.put("tax_amount", new BigDecimal("1300.00"));
        shrawanBill.put("total_amount", new BigDecimal("11300.00"));
        shrawanBill.put("status", "APPROVED");

        Map<String, Object> bhadraBill = new HashMap<>();
        bhadraBill.put("id", 502L);
        bhadraBill.put("invoice_number", "BILL-BHADRA-1");
        bhadraBill.put("invoice_date", LocalDate.of(2024, 8, 25)); // Bhadra (Month 5)
        bhadraBill.put("subtotal_amount", new BigDecimal("20000.00"));
        bhadraBill.put("tax_amount", new BigDecimal("2600.00"));
        bhadraBill.put("total_amount", new BigDecimal("22600.00"));
        bhadraBill.put("status", "APPROVED");

        when(jdbc.queryForList(anyString(), any(Object[].class))).thenAnswer(invocation -> {
            String sql = invocation.getArgument(0, String.class);
            if (sql.contains("FROM purchase_invoices")) {
                return List.of(shrawanBill, bhadraBill);
            }
            return List.of();
        });

        // Filter for Bhadra (Month 5)
        Annex8PurchaseBookResponse response = service.generateReport(tenantId, companyId, null, 5);
        assertThat(response.entries()).hasSize(1);
        assertThat(response.entries().get(0).invoiceNumber()).isEqualTo("BILL-BHADRA-1");
        assertThat(response.totalTaxableAmount()).isEqualByComparingTo("20000.00");
    }
}

