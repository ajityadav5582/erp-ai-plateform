package com.erp.business.reports.tax.irdaudit;

import com.erp.business.reports.tax.irdaudit.IrdAuditDtos.Annexure13Response;
import com.erp.business.reports.tax.irdaudit.IrdAuditDtos.Annexure13Row;
import com.erp.business.reports.tax.irdaudit.IrdAuditDtos.BalanceConfirmationResponse;
import com.erp.business.reports.tax.irdaudit.IrdAuditDtos.OneLakhPartiesResponse;
import com.erp.business.reports.tax.irdaudit.IrdAuditDtos.OneLakhPartyRow;
import org.junit.jupiter.api.BeforeEach;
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

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.lenient;

@ExtendWith(MockitoExtension.class)
class IrdAuditReportServiceTest {

    @Mock
    private JdbcTemplate jdbcTemplate;

    private IrdAuditReportServiceImpl service;

    @BeforeEach
    void setUp() {
        service = new IrdAuditReportServiceImpl(jdbcTemplate);
    }

    @Test
    void oneLakhAndAnnexure13_mergesSamePanAcrossCustomerAndSupplier_isolatesBlankPan_netsReturns_andSeparatesWalkInPos() {
        stubDataset(
                // Customers:
                // 1: Shared PAN "301 234 567" (Customer 101)
                // 2: Blank PAN Customer A (id 102)
                // 3: Blank PAN Customer B (id 103)
                List.of(
                        customerRow(101L, "C-101", "Himalayan Traders Pvt Ltd", "301 234 567", true),
                        customerRow(102L, "C-102", "Walk-In Account Alpha", "", true),
                        customerRow(103L, "C-103", "Retail Cash Buyer Beta", null, true)
                ),
                // Suppliers:
                // 1: Shared PAN "301234567" (Supplier 201) -> MUST merge with Customer 101 under PAN:301234567
                // 2: Blank PAN Supplier C (id 202) -> MUST stay isolated under SUPP:202
                List.of(
                        supplierRow(201L, "S-201", "Himalayan Traders Pvt Ltd (Vendor)", "301234567", true),
                        supplierRow(202L, "S-202", "Local Farmer Unregistered", "   ", true)
                ),
                // Sales invoices (cancelled/draft already excluded by SQL predicate; returned rows reflect posted/active):
                List.of(
                        salesInvoiceRow(101L, "C-101", "Himalayan Traders Pvt Ltd", "301234567",
                                "110000.00", "14300.00", "124300.00", "50000.00", "74300.00"),
                        salesInvoiceRow(102L, "C-102", "Walk-In Account Alpha", "",
                                "120000.00", "15600.00", "135600.00", "135600.00", "0.00"),
                        salesInvoiceRow(103L, "C-103", "Retail Cash Buyer Beta", null,
                                "60000.00", "7800.00", "67800.00", "67800.00", "0.00")
                ),
                // POS un-invoiced completed transactions:
                // Row 1: Anonymous walk-in (customer_id NULL, pan blank) -> walkInPosSummary footnote ONLY
                // Row 2: Named Customer 103 with 50,000 net -> pushes C-103 total net sales to 110,000 (>= 100,000)
                List.of(
                        posRow(null, "Walk-In Customer", "", "45000.00", "5850.00", "50850.00"),
                        posRow(103L, "Retail Cash Buyer Beta", "", "50000.00", "6500.00", "56500.00")
                ),
                // Sales returns (netted out of Customer 101: 110,000 - 20,000 = 90,000 net sales):
                List.of(
                        salesReturnRow(101L, "Himalayan Traders Pvt Ltd", "301234567",
                                "20000.00", "2600.00", "22600.00")
                ),
                // Purchase invoices:
                // Supplier 201 (same PAN as C-101): 70,000 net purchases (combined with 90k net sales => 160k activity)
                // Supplier 202 (blank PAN): 105,000 net purchases
                List.of(
                        purchaseInvoiceRow(201L, "S-201", "Himalayan Traders Pvt Ltd (Vendor)", "301234567",
                                "70000.00", "9100.00", "79100.00", "40000.00", "39100.00"),
                        purchaseInvoiceRow(202L, "S-202", "Local Farmer Unregistered", "",
                                "105000.00", "0.00", "105000.00", "105000.00", "0.00")
                ),
                // Purchase returns: Supplier 201 returned 10,000 -> net purchase 60,000 (still 90k+60k = 150k total activity)
                List.of(
                        purchaseReturnRow(201L, "Himalayan Traders Pvt Ltd (Vendor)", "301234567",
                                "10000.00", "1300.00", "11300.00")
                ),
                // Subledger GL lines:
                // C-101 opening before FY start (2082-03-31 / 2025-07-15): DR 25,000, CR 5,000 => opening +20,000 DR
                // S-201 period inside FY (2082-04-05 / 2025-07-21): DR 40,000, CR 79,100
                List.of(
                        glRow("CUSTOMER", 101L, LocalDate.of(2025, 7, 10), "25000.00", "5000.00"),
                        glRow("CUSTOMER", 101L, LocalDate.of(2025, 8, 5), "101700.00", "50000.00"),
                        glRow("SUPPLIER", 201L, LocalDate.of(2025, 8, 6), "40000.00", "79100.00")
                )
        );

        // Assert One Lakh Above report
        OneLakhPartiesResponse oneLakh = service.getOneLakhParties(
                1L, 3L, 3L, new BigDecimal("100000.00"), "ALL", 1L);

        assertThat(oneLakh.entries()).hasSize(4);
        assertThat(oneLakh.missingPanCount()).isEqualTo(3);

        // Merged PAN:301234567 row combines C-101 net sales (90,000) + S-201 net purchases (60,000) = 150,000
        OneLakhPartyRow mergedRow = oneLakh.entries().stream()
                .filter(r -> "PAN:301234567".equals(r.partyKey()))
                .findFirst()
                .orElseThrow();
        assertThat(mergedRow.partyType()).isEqualTo("BOTH");
        assertThat(mergedRow.netTaxableSales()).isEqualByComparingTo("90000.00");
        assertThat(mergedRow.netTaxablePurchases()).isEqualByComparingTo("60000.00");
        assertThat(mergedRow.totalNetActivity()).isEqualByComparingTo("150000.00");
        assertThat(mergedRow.missingPan()).isFalse();

        // Blank PAN parties are NEVER merged together
        List<String> keys = oneLakh.entries().stream().map(OneLakhPartyRow::partyKey).toList();
        assertThat(keys).contains("CUST:102", "CUST:103", "SUPP:202");

        // C-103 combined invoice (60k) + POS (50k) = 110k
        OneLakhPartyRow cust103 = oneLakh.entries().stream()
                .filter(r -> "CUST:103".equals(r.partyKey()))
                .findFirst()
                .orElseThrow();
        assertThat(cust103.netTaxableSales()).isEqualByComparingTo("110000.00");

        // Assert Annexure 13 report & Walk-in POS separation
        Annexure13Response annex13 = service.getAnnexure13(1L, 3L, 3L, 1L);
        assertThat(annex13.walkInPosSummary().transactionCount()).isEqualTo(1);
        assertThat(annex13.walkInPosSummary().netTaxableSales()).isEqualByComparingTo("45000.00");
        assertThat(annex13.walkInPosSummary().salesVat()).isEqualByComparingTo("5850.00");
        assertThat(annex13.walkInPosSummary().grossSales()).isEqualByComparingTo("50850.00");

        Annexure13Row mergedAnnex = annex13.entries().stream()
                .filter(r -> "PAN:301234567".equals(r.partyKey()))
                .findFirst()
                .orElseThrow();
        // Combined GL opening = +20,000 DR; period = (101,700 - 50,000) + (40,000 - 79,100) = +51,700 - 39,100 = +12,600
        // Closing = +32,600 DR
        assertThat(mergedAnnex.openingBalance()).isEqualByComparingTo("20000.00");
        assertThat(mergedAnnex.openingBalanceSide()).isEqualTo("DR");
        assertThat(mergedAnnex.closingBalance()).isEqualByComparingTo("32600.00");
        assertThat(mergedAnnex.closingBalanceSide()).isEqualTo("DR");
    }

    @Test
    void balanceConfirmation_computesOpeningPeriodClosingSubledgerCorrectly() {
        stubDataset(
                List.of(customerRow(101L, "C-101", "Everest Distributors", "600112233", true)),
                List.of(),
                List.of(salesInvoiceRow(101L, "C-101", "Everest Distributors", "600112233",
                        "100000.00", "13000.00", "113000.00", "60000.00", "53000.00")),
                List.of(),
                List.of(),
                List.of(),
                List.of(),
                List.of(
                        glRow("CUSTOMER", 101L, LocalDate.of(2025, 7, 10), "30000.00", "10000.00"),
                        glRow("CUSTOMER", 101L, LocalDate.of(2025, 9, 12), "113000.00", "60000.00")
                )
        );
        lenient().when(jdbcTemplate.queryForList(
                org.mockito.ArgumentMatchers.contains("FROM customers WHERE id = ?"),
                any(Object[].class)
        )).thenReturn(List.of(customerRow(101L, "C-101", "Everest Distributors", "600112233", true)));

        BalanceConfirmationResponse letter = service.getBalanceConfirmation(1L, 3L, "CUSTOMER", 101L, 3L, 1L);

        assertThat(letter.partyName()).isEqualTo("Everest Distributors");
        assertThat(letter.partyPan()).isEqualTo("600112233");
        assertThat(letter.openingBalance()).isEqualByComparingTo("20000.00");
        assertThat(letter.openingSide()).isEqualTo("DR");
        assertThat(letter.periodDebit()).isEqualByComparingTo("113000.00");
        assertThat(letter.periodCredit()).isEqualByComparingTo("60000.00");
        assertThat(letter.closingBalance()).isEqualByComparingTo("73000.00");
        assertThat(letter.closingSide()).isEqualTo("DR");
        assertThat(letter.invoiceCount()).isEqualTo(1);
        assertThat(letter.totalInvoicedAmount()).isEqualByComparingTo("113000.00");
        assertThat(letter.totalSettledAmount()).isEqualByComparingTo("60000.00");
        assertThat(letter.outstandingInvoiceBalance()).isEqualByComparingTo("53000.00");
    }

    @SuppressWarnings("unchecked")
    private void stubDataset(
            List<Map<String, Object>> customers,
            List<Map<String, Object>> suppliers,
            List<Map<String, Object>> salesInvoices,
            List<Map<String, Object>> posTransactions,
            List<Map<String, Object>> salesReturns,
            List<Map<String, Object>> purchaseInvoices,
            List<Map<String, Object>> purchaseReturns,
            List<Map<String, Object>> glLines
    ) {
        lenient().when(jdbcTemplate.queryForList(anyString(), any(Object[].class))).thenAnswer(inv -> {
            String sql = inv.getArgument(0, String.class);
            if (sql.contains("FROM companies")) {
                return List.of(mapOf(
                        "company_name", "Kodbiz Trading Pvt Ltd",
                        "legal_name", "Kodbiz Trading Private Limited",
                        "pan_number", "609988776",
                        "address", "Kathmandu, Nepal",
                        "phone", "01-5550000",
                        "email", "accounts@kodbiz.com"
                ));
            }
            if (sql.contains("FROM company_fiscal_years")) {
                return List.of(mapOf(
                        "id", 3L,
                        "code", "2082/83",
                        "start_date_ad", Date.valueOf(LocalDate.of(2025, 7, 17)),
                        "end_date_ad", Date.valueOf(LocalDate.of(2026, 7, 16)),
                        "start_date_bs", "2082-04-01",
                        "end_date_bs", "2083-03-31"
                ));
            }
            if (sql.contains("FROM customers WHERE tenant_id")) {
                return customers;
            }
            if (sql.contains("FROM suppliers WHERE tenant_id")) {
                return suppliers;
            }
            if (sql.contains("FROM journal_voucher_lines")) {
                return glLines;
            }
            if (sql.contains("FROM pos_transactions pt")) {
                return posTransactions;
            }
            if (sql.contains("FROM sales_invoices si")) {
                return salesInvoices;
            }
            if (sql.contains("FROM sales_returns sr")) {
                return salesReturns;
            }
            if (sql.contains("FROM purchase_invoices pi")) {
                return purchaseInvoices;
            }
            if (sql.contains("FROM purchase_returns pr")) {
                return purchaseReturns;
            }
            return List.of();
        });
    }

    private static Map<String, Object> customerRow(Long id, String code, String name, String pan, boolean active) {
        return mapOf("id", id, "code", code, "name", name, "pan_number", pan,
                "address", "Kathmandu", "phone", "9800000000", "email", "party@example.com", "is_active", active);
    }

    private static Map<String, Object> supplierRow(Long id, String code, String name, String pan, boolean active) {
        return mapOf("id", id, "code", code, "name", name, "pan_number", pan,
                "address", "Lalitpur", "phone", "9800000001", "email", "vendor@example.com", "is_active", active);
    }

    private static Map<String, Object> salesInvoiceRow(
            Long custId, String code, String name, String pan,
            String net, String vat, String gross, String paid, String bal
    ) {
        return mapOf("customer_id", custId, "customer_code", code, "customer_name", name,
                "customer_pan_number", pan, "net_sales", new BigDecimal(net),
                "vat_amount", new BigDecimal(vat), "total_amount", new BigDecimal(gross),
                "paid_amount", new BigDecimal(paid), "balance_amount", new BigDecimal(bal));
    }

    private static Map<String, Object> posRow(Long custId, String name, String pan, String net, String vat, String gross) {
        return mapOf("customer_id", custId, "customer_name", name, "customer_pan_number", pan,
                "net_sales", new BigDecimal(net), "vat_amount", new BigDecimal(vat), "total_amount", new BigDecimal(gross));
    }

    private static Map<String, Object> salesReturnRow(Long custId, String name, String pan, String net, String vat, String gross) {
        return mapOf("customer_id", custId, "customer_name", name, "customer_pan_number", pan,
                "net_amount", new BigDecimal(net), "vat_amount", new BigDecimal(vat), "total_amount", new BigDecimal(gross));
    }

    private static Map<String, Object> purchaseInvoiceRow(
            Long suppId, String code, String name, String pan,
            String net, String vat, String gross, String paid, String bal
    ) {
        return mapOf("supplier_id", suppId, "supplier_code", code, "supplier_name", name,
                "supplier_pan", pan, "net_purchases", new BigDecimal(net),
                "vat_amount", new BigDecimal(vat), "total_amount", new BigDecimal(gross),
                "paid_amount", new BigDecimal(paid), "balance_amount", new BigDecimal(bal));
    }

    private static Map<String, Object> purchaseReturnRow(Long suppId, String name, String pan, String net, String vat, String gross) {
        return mapOf("supplier_id", suppId, "supplier_name", name, "supplier_pan_number", pan,
                "net_amount", new BigDecimal(net), "vat_amount", new BigDecimal(vat), "total_amount", new BigDecimal(gross));
    }

    private static Map<String, Object> glRow(String type, Long subId, LocalDate date, String dr, String cr) {
        return mapOf("subledger_type", type, "subledger_id", subId,
                "voucher_date", Date.valueOf(date),
                "debit_amount", new BigDecimal(dr),
                "credit_amount", new BigDecimal(cr));
    }

    private static Map<String, Object> mapOf(Object... kv) {
        Map<String, Object> map = new HashMap<>();
        for (int i = 0; i < kv.length; i += 2) {
            map.put((String) kv[i], kv[i + 1]);
        }
        return map;
    }
}
