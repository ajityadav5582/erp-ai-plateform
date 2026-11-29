package com.erp.business.reports.vat.annex7;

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
class DebitNoteRegisterServiceTest {

    @Mock
    private JdbcTemplate jdbc;

    @InjectMocks
    private DebitNoteRegisterServiceImpl service;

    @Test
    @DisplayName("Generate Annex 7 returns correctly formatted statutory debit notes register")
    void generateReport_returnsStatutoryAnnex7() {
        Long tenantId = 1L;
        Long companyId = 1L;
        Long fiscalYearId = 100L;

        Map<String, Object> row1 = new HashMap<>();
        row1.put("id", 1L);
        row1.put("debit_note_number", "DN-2081-001");
        row1.put("return_date", LocalDate.of(2024, 8, 20));
        row1.put("return_date_np", "2081-05-04");
        row1.put("invoice_number", "PINV-2081-0045");
        row1.put("supplier_name", "Himalayan Tech Supplies");
        row1.put("supplier_pan_number", "600987654");
        row1.put("item_name", "Dell Latitude 5440 Laptop");
        row1.put("return_quantity", new BigDecimal("2.000000"));
        row1.put("uom_code", "PCS");
        row1.put("tax_category", "TAXABLE");
        row1.put("unit_price", new BigDecimal("50000.0000"));
        row1.put("reason", "Damaged motherboard upon delivery");
        row1.put("status", "POSTED");

        Map<String, Object> row2 = new HashMap<>();
        row2.put("id", 2L);
        row2.put("debit_note_number", "DN-2081-002");
        row2.put("return_date", LocalDate.of(2024, 8, 22));
        row2.put("return_date_np", "2081-05-06");
        row2.put("invoice_number", "PINV-2081-0072");
        row2.put("supplier_name", "Kathmandu Stationary");
        row2.put("supplier_pan_number", "600111222");
        row2.put("item_name", "Tax Exempt Educational Books");
        row2.put("return_quantity", new BigDecimal("10.000000"));
        row2.put("uom_code", "PCS");
        row2.put("tax_category", "EXEMPT");
        row2.put("unit_price", new BigDecimal("500.0000"));
        row2.put("reason", "Wrong edition received");
        row2.put("status", "POSTED");

        when(jdbc.queryForList(anyString(), any(Object[].class))).thenAnswer(invocation -> {
            String sql = invocation.getArgument(0, String.class);
            if (sql.contains("FROM companies")) {
                return List.of(Map.of("company_name", "Everest Traders Pvt Ltd", "pan_number", "300123456"));
            }
            if (sql.contains("FROM company_fiscal_years")) {
                return List.of(Map.of("code", "2081/82"));
            }
            if (sql.contains("FROM purchase_returns")) {
                return List.of(row1, row2);
            }
            return List.of();
        });

        Annex7DebitNoteResponse response = service.generateReport(tenantId, companyId, fiscalYearId, null);

        assertThat(response.companyName()).isEqualTo("Everest Traders Pvt Ltd");
        assertThat(response.companyPan()).isEqualTo("300123456");
        assertThat(response.fiscalYearCode()).isEqualTo("2081/82");
        assertThat(response.totalRecords()).isEqualTo(2);

        // Row 1: 2 * 50,000 = 100,000 Taxable + 13,000 VAT = 113,000 Total
        // Row 2: 10 * 500 = 5,000 Exempt
        assertThat(response.totalTaxableAmount()).isEqualByComparingTo("100000.00");
        assertThat(response.totalExemptAmount()).isEqualByComparingTo("5000.00");
        assertThat(response.totalVatAmount()).isEqualByComparingTo("13000.00");
        assertThat(response.grandTotalAmount()).isEqualByComparingTo("118000.00");

        assertThat(response.entries()).hasSize(2);
        assertThat(response.entries().get(0).debitNoteNumber()).isEqualTo("DN-2081-001");
        assertThat(response.entries().get(0).supplierName()).isEqualTo("Himalayan Tech Supplies");
        assertThat(response.entries().get(0).taxableAmount()).isEqualByComparingTo("100000.00");
        assertThat(response.entries().get(0).vatAmount()).isEqualByComparingTo("13000.00");
    }
}
