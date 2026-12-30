package com.erp.business.reports.vat.annex9;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.jdbc.core.JdbcTemplate;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class CreditNoteRegisterServiceTest {

    @Mock
    private JdbcTemplate jdbc;

    @InjectMocks
    private CreditNoteRegisterServiceImpl service;

    @Test
    @DisplayName("Generate Annex 9 returns correctly formatted statutory sales returns register")
    void generateReport_returnsStatutoryAnnex9() {
        Long tenantId = 1L;
        Long companyId = 1L;
        Long fiscalYearId = 100L;

        Map<String, Object> wholesaleRow = new HashMap<>();
        wholesaleRow.put("id", 1L);
        wholesaleRow.put("credit_note_number", "CN-2081-001");
        wholesaleRow.put("return_date", LocalDate.of(2024, 8, 20));
        wholesaleRow.put("return_date_np", "2081-05-04");
        wholesaleRow.put("invoice_number", "INV-2081-0045");
        wholesaleRow.put("customer_name", "Everest Electronics");
        wholesaleRow.put("customer_pan_number", "300987654");
        wholesaleRow.put("item_name", "Sony Headphones");
        wholesaleRow.put("quantity", new BigDecimal("2.000000"));
        wholesaleRow.put("uom_code", "PCS");
        wholesaleRow.put("vat_type", "TAXABLE");
        wholesaleRow.put("unit_price", new BigDecimal("5000.0000"));
        wholesaleRow.put("reason", "Defective ear pad");
        wholesaleRow.put("status", "POSTED");

        when(jdbc.queryForList(anyString(), any(Object[].class)))
                .thenAnswer(invocation -> {
                    String sql = invocation.getArgument(0);
                    if (sql.contains("FROM sales_returns")) {
                        return List.of(wholesaleRow);
                    }
                    if (sql.contains("FROM pos_transactions")) {
                        return Collections.emptyList();
                    }
                    return Collections.emptyList();
                });

        Annex9CreditNoteResponse response = service.generateReport(tenantId, companyId, fiscalYearId, null);

        assertThat(response).isNotNull();
        assertThat(response.entries()).hasSize(1);
        assertThat(response.totalRecords()).isEqualTo(1);
        assertThat(response.entries().get(0).creditNoteNumber()).isEqualTo("CN-2081-001");
        assertThat(response.entries().get(0).source()).isEqualTo("WHOLESALE");
        // Taxable: 2 * 5000 = 10000
        assertThat(response.totalTaxableAmount()).isEqualByComparingTo("10000.00");
        // 13% VAT: 1300
        assertThat(response.totalVatAmount()).isEqualByComparingTo("1300.00");
        // Grand Total: 11300
        assertThat(response.grandTotalAmount()).isEqualByComparingTo("11300.00");
    }

    @Test
    @DisplayName("Generate Annex 9 scopes SQL by tenantId, companyId, fiscalYearId and branchId")
    void generateReport_scopesByTenantCompanyFiscalYearBranch() {
        Long tenantId = 7L;
        Long companyId = 42L;
        Long fiscalYearId = 2081L;
        Long branchId = 5L;

        Map<String, Object> wholesaleRow = new HashMap<>();
        wholesaleRow.put("id", 1L);
        wholesaleRow.put("credit_note_number", "CN-2081-001");
        wholesaleRow.put("return_date", LocalDate.of(2024, 8, 20));
        wholesaleRow.put("return_date_np", "2081-05-04");
        wholesaleRow.put("invoice_number", "INV-2081-0045");
        wholesaleRow.put("customer_name", "Everest Electronics");
        wholesaleRow.put("customer_pan_number", "300987654");
        wholesaleRow.put("vat_type", "TAXABLE");
        wholesaleRow.put("quantity", BigDecimal.ONE);
        wholesaleRow.put("unit_price", new BigDecimal("1000.00"));
        wholesaleRow.put("status", "POSTED");

        when(jdbc.queryForList(anyString(), any(Object[].class)))
                .thenAnswer(invocation -> {
                    String sql = invocation.getArgument(0);
                    if (sql.contains("FROM sales_returns")) {
                        assertThat(sql).contains("sr.tenant_id = ?");
                        assertThat(sql).contains("sr.company_id = ?");
                        assertThat(sql).contains("sr.fiscal_year_id = ?");
                        assertThat(sql).contains("sr.branch_id = ?");
                        assertThat(sql).contains("sr.status != 'CANCELLED'");
                        return List.of(wholesaleRow);
                    }
                    if (sql.contains("FROM companies")) {
                        assertThat(sql).contains("WHERE id = ? AND tenant_id = ?").doesNotContain("WHERE company_id = ?");
                        return Collections.emptyList();
                    }
                    if (sql.contains("FROM company_fiscal_years")) {
                        return Collections.emptyList();
                    }
                    if (sql.contains("FROM pos_transactions")) {
                        return Collections.emptyList();
                    }
                    return Collections.emptyList();
                });

        Annex9CreditNoteResponse response = service.generateReport(tenantId, companyId, fiscalYearId, null, branchId);

        assertThat(response).isNotNull();
        assertThat(response.entries()).hasSize(1);
        assertThat(response.entries().get(0).creditNoteNumber()).isEqualTo("CN-2081-001");
    }

    @Test
    @DisplayName("Generate Annex 9 returns empty when no sales returns exist")
    void generateReport_emptyWhenNoSalesReturns() {
        Long tenantId = 1L;
        Long companyId = 1L;
        Long fiscalYearId = 100L;

        when(jdbc.queryForList(anyString(), any(Object[].class)))
                .thenReturn(Collections.emptyList());

        Annex9CreditNoteResponse response = service.generateReport(tenantId, companyId, fiscalYearId, null);

        assertThat(response).isNotNull();
        assertThat(response.entries()).isEmpty();
        assertThat(response.totalRecords()).isZero();
        assertThat(response.totalTaxableAmount()).isEqualByComparingTo("0.00");
        assertThat(response.grandTotalAmount()).isEqualByComparingTo("0.00");
    }

    @Test
    @DisplayName("Generate Annex 9 filters by Nepali month correctly")
    void generateReport_filtersByNepaliMonth() {
        Long tenantId = 1L;
        Long companyId = 1L;
        Long fiscalYearId = 100L;

        // Date in Bhadra (month 5 in Bikram Sambat)
        Map<String, Object> bhadraRow = new HashMap<>();
        bhadraRow.put("id", 1L);
        bhadraRow.put("credit_note_number", "CN-2081-001");
        bhadraRow.put("return_date", LocalDate.of(2024, 8, 20)); // 2081-05-04 (Bhadra)
        bhadraRow.put("invoice_number", "INV-2081-0045");
        bhadraRow.put("customer_name", "Everest Electronics");
        bhadraRow.put("vat_type", "TAXABLE");
        bhadraRow.put("quantity", BigDecimal.ONE);
        bhadraRow.put("unit_price", new BigDecimal("1000.00"));
        bhadraRow.put("status", "POSTED");

        when(jdbc.queryForList(anyString(), any(Object[].class)))
                .thenAnswer(invocation -> {
                    String sql = invocation.getArgument(0);
                    if (sql.contains("FROM sales_returns")) {
                        return List.of(bhadraRow);
                    }
                    return Collections.emptyList();
                });

        // Querying for Month 4 (Shrawan) should yield 0 records
        Annex9CreditNoteResponse shrawan = service.generateReport(tenantId, companyId, fiscalYearId, 4);
        assertThat(shrawan.entries()).isEmpty();

        // Querying for Month 5 (Bhadra) should yield the record
        Annex9CreditNoteResponse bhadra = service.generateReport(tenantId, companyId, fiscalYearId, 5);
        assertThat(bhadra.entries()).hasSize(1);
    }
}

