package com.erp.business.reports.vat.annex8;

import com.erp.business.reports.vat.annex10.VatReturnResponse;
import com.erp.business.reports.vat.annex10.VatReturnServiceImpl;
import org.junit.jupiter.api.Test;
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

class ImportPurchaseReportingTest {

    @Test
    void purchaseBookAndAnnex10SeparateImportsAndCarryCustomsDeclarationNo() {
        JdbcTemplate jdbc = mock(JdbcTemplate.class);
        PurchaseBookServiceImpl bookService = new PurchaseBookServiceImpl(jdbc);
        VatReturnServiceImpl vatService = new VatReturnServiceImpl(jdbc);

        Map<String, Object> importRow = new HashMap<>();
        importRow.put("id", 901L);
        importRow.put("invoice_number", "IMP-2083-01");
        importRow.put("invoice_date", LocalDate.of(2024, 8, 25)); // Bhadra (month 5)
        importRow.put("supplier_name", "Global Machinery Ltd");
        importRow.put("supplier_vat_number", null);
        importRow.put("subtotal_amount", new BigDecimal("1000.00"));
        importRow.put("tax_amount", new BigDecimal("260.00"));
        importRow.put("total_amount", new BigDecimal("1760.00"));
        importRow.put("status", "APPROVED");
        importRow.put("branch_id", 1L);
        importRow.put("is_import", true);
        importRow.put("customs_declaration_no", "CUS-83-0991");
        importRow.put("import_taxable_base", new BigDecimal("2000.00"));

        when(jdbc.queryForList(anyString(), any(Object[].class))).thenAnswer(inv -> {
            String sql = inv.getArgument(0, String.class);
            if (sql.contains("FROM companies")) {
                return List.of(Map.of("company_name", "Demo Trading", "pan_number", "600123456"));
            }
            if (sql.contains("FROM company_fiscal_years")) {
                return List.of(Map.of("code", "2081/82"));
            }
            if (sql.contains("FROM purchase_invoices")) {
                return List.of(importRow);
            }
            return List.of();
        });

        Annex8PurchaseBookResponse annex8 = bookService.generateReport(1L, 10L, 100L, 5);
        assertThat(annex8.entries()).hasSize(1);
        assertThat(annex8.entries().get(0).isImport()).isTrue();
        assertThat(annex8.entries().get(0).customsDeclarationNumber()).isEqualTo("CUS-83-0991");
        assertThat(annex8.entries().get(0).taxableAmount()).isEqualByComparingTo("2000.00");
        assertThat(annex8.entries().get(0).vatAmount()).isEqualByComparingTo("260.00");

        VatReturnResponse vatReturn = vatService.compute(1L, 10L, 100L, 5);
        assertThat(vatReturn.importPurchasesTaxable()).isEqualByComparingTo("2000.00");
        assertThat(vatReturn.taxableLocalPurchases()).isEqualByComparingTo("0");
        assertThat(vatReturn.totalEligibleInputVat()).isEqualByComparingTo("260.00");
    }
}
