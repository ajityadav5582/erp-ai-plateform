package com.erp.business.reports.tax.excise;

import com.erp.platform.common.nepali.date.NepaliDate;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;

import java.math.BigDecimal;
import java.sql.Date;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class ExciseReportServiceImplTest {

    private JdbcTemplate jdbc;
    private ExciseReportServiceImpl service;

    @BeforeEach
    void setUp() {
        jdbc = mock(JdbcTemplate.class);
        service = new ExciseReportServiceImpl(jdbc);
    }

    @Test
    @DisplayName("Schedule 4-Nga worksheet computes output excise, export zero-excise, claim-back credit, and net payable")
    void computesWorksheetAndRegisters() {
        LocalDate sampleDate = NepaliDate.of(2083, 4, 15).toAdDate();

        when(jdbc.queryForList(contains("FROM public.companies"), eq(10L), eq(1L)))
                .thenReturn(List.of(Map.of(
                        "company_name", "Himalayan Distillery",
                        "pan_number", "601122334",
                        "excise_enabled", true,
                        "excise_license_no", "EX-2083-01"
                )));

        when(jdbc.queryForList(contains("FROM public.sales_invoices si"), any(Object[].class)))
                .thenReturn(List.of(
                        Map.ofEntries(
                                Map.entry("invoice_id", 100L),
                                Map.entry("invoice_number", "SL-001"),
                                Map.entry("invoice_date", Date.valueOf(sampleDate)),
                                Map.entry("invoice_date_np", "2083-04-15"),
                                Map.entry("customer_name", "Local Distributor"),
                                Map.entry("customer_pan_number", "301122334"),
                                Map.entry("vat_amount", new BigDecimal("1365.00")),
                                Map.entry("total_amount", new BigDecimal("11865.00")),
                                Map.entry("line_amount", new BigDecimal("9500.00")),
                                Map.entry("excise_amount", new BigDecimal("1000.00")),
                                Map.entry("vat_type", "TAXABLE")
                        ),
                        Map.ofEntries(
                                Map.entry("invoice_id", 101L),
                                Map.entry("invoice_number", "SL-002"),
                                Map.entry("invoice_date", Date.valueOf(sampleDate)),
                                Map.entry("invoice_date_np", "2083-04-15"),
                                Map.entry("customer_name", "Export Buyer"),
                                Map.entry("customer_pan_number", ""),
                                Map.entry("vat_amount", BigDecimal.ZERO),
                                Map.entry("total_amount", new BigDecimal("5000.00")),
                                Map.entry("line_amount", new BigDecimal("5000.00")),
                                Map.entry("excise_amount", BigDecimal.ZERO),
                                Map.entry("vat_type", "EXPORT")
                        )
                ));

        when(jdbc.queryForList(contains("FROM public.purchase_invoices pi"), any(Object[].class)))
                .thenReturn(List.of(
                        Map.ofEntries(
                                Map.entry("invoice_id", 200L),
                                Map.entry("invoice_number", "PB-001"),
                                Map.entry("invoice_date", Date.valueOf(sampleDate)),
                                Map.entry("supplier_name", "Ethanol Supplier"),
                                Map.entry("supplier_tax_id", "609988776"),
                                Map.entry("item_code", "RAW-1"),
                                Map.entry("item_name", "ENA Spirit"),
                                Map.entry("line_amount", new BigDecimal("4000.00")),
                                Map.entry("excise_amount", new BigDecimal("300.00")),
                                Map.entry("excise_claim_back", true)
                        ),
                        Map.ofEntries(
                                Map.entry("invoice_id", 201L),
                                Map.entry("invoice_number", "PB-002"),
                                Map.entry("invoice_date", Date.valueOf(sampleDate)),
                                Map.entry("supplier_name", "Bottle Supplier"),
                                Map.entry("supplier_tax_id", "605544332"),
                                Map.entry("item_code", "PKG-1"),
                                Map.entry("item_name", "Glass Bottle"),
                                Map.entry("line_amount", new BigDecimal("1000.00")),
                                Map.entry("excise_amount", new BigDecimal("50.00")),
                                Map.entry("excise_claim_back", false)
                        )
                ));

        when(jdbc.queryForObject(anyString(), eq(BigDecimal.class), any(Object[].class)))
                .thenReturn(new BigDecimal("200.00"), new BigDecimal("50.00"));

        ExciseReturnWorksheetResponse ws = service.getWorksheet(1L, 10L, 1L, 2083, 4, null);

        assertThat(ws.exciseEnabled()).isTrue();
        assertThat(ws.exciseLicenseNo()).isEqualTo("EX-2083-01");
        assertThat(ws.excisableSalesValue()).isEqualByComparingTo("9500.00");
        assertThat(ws.exportSalesValue()).isEqualByComparingTo("5000.00");
        assertThat(ws.outputExciseDebit()).isEqualByComparingTo("1000.00");
        assertThat(ws.excisePurchaseValue()).isEqualByComparingTo("5000.00");
        assertThat(ws.inputExciseCredit()).isEqualByComparingTo("300.00");
        assertThat(ws.capitalizedExciseAmount()).isEqualByComparingTo("50.00");
        assertThat(ws.creditBroughtForward()).isEqualByComparingTo("150.00");
        assertThat(ws.totalAvailableCredit()).isEqualByComparingTo("450.00");
        assertThat(ws.netExcisePayable()).isEqualByComparingTo("550.00");
        assertThat(ws.creditCarriedForward()).isEqualByComparingTo("0.00");
    }
}
