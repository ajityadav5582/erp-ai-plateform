package com.erp.business.reports.aging;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.jdbc.core.JdbcTemplate;

import java.math.BigDecimal;
import java.sql.Date;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AgedReportServiceTest {

    @Mock
    private JdbcTemplate jdbc;

    @InjectMocks
    private AgedReportServiceImpl agedReportService;

    private final Long tenantId = 1L;
    private final Long companyId = 10L;
    private final LocalDate asOfDate = LocalDate.of(2024, 8, 1);

    @Test
    @DisplayName("generateAgedReceivables correctly categorizes invoices into current, 30, 60, 90, 90+ buckets")
    void generateAgedReceivables_bucketsCategorizedCorrectly() {
        // Mock company
        Map<String, Object> comp = new HashMap<>();
        comp.put("company_name", "Himalayan Tech Pvt Ltd");
        comp.put("pan_number", "600123456");
        when(jdbc.queryForList(contains("FROM companies WHERE id = ? AND tenant_id = ?"), eq(companyId), eq(tenantId)))
                .thenReturn(List.of(comp));

        // Rows for sales invoices:
        // Invoice 1: Due on 2024-08-05 (Current, overdue <= 0) -> 10,000
        // Invoice 2: Due on 2024-07-20 (12 days overdue -> 1-30) -> 20,000
        // Invoice 3: Due on 2024-06-25 (37 days overdue -> 31-60) -> 30,000
        // Invoice 4: Due on 2024-05-20 (73 days overdue -> 61-90) -> 40,000
        // Invoice 5: Due on 2024-04-01 (122 days overdue -> 90+) -> 50,000
        List<Map<String, Object>> invoices = new ArrayList<>();
        invoices.add(createInvoiceRow(101L, "INV-001", "2024-08-01", "2024-08-05", 1L, "CUST-01", "Kathmandu Traders", "300111222", new BigDecimal("10000.00")));
        invoices.add(createInvoiceRow(102L, "INV-002", "2024-07-10", "2024-07-20", 1L, "CUST-01", "Kathmandu Traders", "300111222", new BigDecimal("20000.00")));
        invoices.add(createInvoiceRow(103L, "INV-003", "2024-06-15", "2024-06-25", 1L, "CUST-01", "Kathmandu Traders", "300111222", new BigDecimal("30000.00")));
        invoices.add(createInvoiceRow(104L, "INV-004", "2024-05-10", "2024-05-20", 2L, "CUST-02", "Pokhara Distributors", "300333444", new BigDecimal("40000.00")));
        invoices.add(createInvoiceRow(105L, "INV-005", "2024-03-20", "2024-04-01", 2L, "CUST-02", "Pokhara Distributors", "300333444", new BigDecimal("50000.00")));

        when(jdbc.queryForList(contains("FROM sales_invoices"), eq(tenantId), eq(companyId), any(Date.class)))
                .thenReturn(invoices);

        AgedReceivablesResponse response = agedReportService.generateAgedReceivables(tenantId, companyId, asOfDate);

        assertNotNull(response);
        assertEquals("Himalayan Tech Pvt Ltd", response.companyName());
        assertEquals(0, response.totalCurrent().compareTo(new BigDecimal("10000.00")));
        assertEquals(0, response.totalDays1To30().compareTo(new BigDecimal("20000.00")));
        assertEquals(0, response.totalDays31To60().compareTo(new BigDecimal("30000.00")));
        assertEquals(0, response.totalDays61To90().compareTo(new BigDecimal("40000.00")));
        assertEquals(0, response.totalDaysOver90().compareTo(new BigDecimal("50000.00")));
        assertEquals(0, response.grandTotalOutstanding().compareTo(new BigDecimal("150000.00")));

        assertEquals(2, response.customers().size());
        AgedReceivablesResponse.CustomerAgingRow cust1 = response.customers().get(0);
        assertEquals("Kathmandu Traders", cust1.customerName());
        assertEquals(0, cust1.totalOutstanding().compareTo(new BigDecimal("60000.00")));
        assertEquals(3, cust1.invoices().size());

        AgedReceivablesResponse.CustomerAgingRow cust2 = response.customers().get(1);
        assertEquals("Pokhara Distributors", cust2.customerName());
        assertEquals(0, cust2.totalOutstanding().compareTo(new BigDecimal("90000.00")));
        assertEquals(2, cust2.invoices().size());
    }

    @Test
    @DisplayName("generateAgedPayables correctly categorizes supplier bills into aging buckets")
    void generateAgedPayables_bucketsCategorizedCorrectly() {
        Map<String, Object> comp = new HashMap<>();
        comp.put("company_name", "Himalayan Tech Pvt Ltd");
        comp.put("pan_number", "600123456");
        when(jdbc.queryForList(contains("FROM companies WHERE id = ? AND tenant_id = ?"), eq(companyId), eq(tenantId)))
                .thenReturn(List.of(comp));

        List<Map<String, Object>> bills = new ArrayList<>();
        // Bill 1: Current -> 15,000
        bills.add(createBillRow(201L, "PINV-001", "2024-07-25", "2024-08-10", 10L, "SUPP-01", "Everest Cement", "400111222", new BigDecimal("15000.00")));
        // Bill 2: 45 days overdue (31-60) -> 25,000
        bills.add(createBillRow(202L, "PINV-002", "2024-06-05", "2024-06-17", 10L, "SUPP-01", "Everest Cement", "400111222", new BigDecimal("25000.00")));

        when(jdbc.queryForList(contains("FROM purchase_invoices"), eq(tenantId), eq(companyId), any(Date.class)))
                .thenReturn(bills);

        AgedPayablesResponse response = agedReportService.generateAgedPayables(tenantId, companyId, asOfDate);

        assertNotNull(response);
        assertEquals(0, response.totalCurrent().compareTo(new BigDecimal("15000.00")));
        assertEquals(0, response.totalDays1To30().compareTo(BigDecimal.ZERO));
        assertEquals(0, response.totalDays31To60().compareTo(new BigDecimal("25000.00")));
        assertEquals(0, response.grandTotalOutstanding().compareTo(new BigDecimal("40000.00")));
        assertEquals(1, response.suppliers().size());
        assertEquals("Everest Cement", response.suppliers().get(0).supplierName());
    }

    @Test
    @DisplayName("generateAgedPayables keeps 180-day unpaid bill in 91-180, flags 181+ days in Over 180, and excludes PAID/CANCELLED")
    void generateAgedPayables_handles180DayBoundaryAndExcludesPaidOrCancelled() {
        Map<String, Object> comp = new HashMap<>();
        comp.put("company_name", "Himalayan Tech Pvt Ltd");
        comp.put("pan_number", "600123456");
        when(jdbc.queryForList(contains("FROM companies WHERE id = ? AND tenant_id = ?"), eq(companyId), eq(tenantId)))
                .thenReturn(List.of(comp));

        // asOfDate is 2024-08-01
        // 180 days before 2024-08-01 is 2024-02-03 -> must stay in 91-180 (not flagged)
        // 181 days before 2024-08-01 is 2024-02-02 -> must land in 180+ and totalOver180Days
        LocalDate exactly180DaysAgo = asOfDate.minusDays(180);
        LocalDate over180DaysAgo = asOfDate.minusDays(181);
        LocalDate ancientDate = asOfDate.minusDays(250);

        List<Map<String, Object>> bills = new ArrayList<>();
        bills.add(createBillRowWithStatus(301L, "PINV-180", exactly180DaysAgo.toString(), exactly180DaysAgo.toString(),
                10L, "SUPP-01", "Everest Cement", "400111222", new BigDecimal("12000.00"), "APPROVED"));
        bills.add(createBillRowWithStatus(302L, "PINV-181", over180DaysAgo.toString(), over180DaysAgo.toString(),
                10L, "SUPP-01", "Everest Cement", "400111222", new BigDecimal("18000.00"), "PARTIALLY_PAID"));
        // Paid / Cancelled / zero-balance bills must be excluded even if older than 180 days
        bills.add(createBillRowWithStatus(303L, "PINV-PAID", ancientDate.toString(), ancientDate.toString(),
                10L, "SUPP-01", "Everest Cement", "400111222", new BigDecimal("50000.00"), "PAID"));
        bills.add(createBillRowWithStatus(304L, "PINV-CANC", ancientDate.toString(), ancientDate.toString(),
                10L, "SUPP-01", "Everest Cement", "400111222", new BigDecimal("40000.00"), "CANCELLED"));

        when(jdbc.queryForList(contains("FROM purchase_invoices"), eq(tenantId), eq(companyId), any(Date.class)))
                .thenReturn(bills);

        AgedPayablesResponse response = agedReportService.generateAgedPayables(tenantId, companyId, asOfDate);

        assertEquals(0, response.totalDays91To180().compareTo(new BigDecimal("12000.00")));
        assertEquals(0, response.totalOver180Days().compareTo(new BigDecimal("18000.00")));
        assertEquals(1L, response.over180BillCount());
        assertEquals(0, response.totalDaysOver90().compareTo(new BigDecimal("30000.00")));
        assertEquals(0, response.grandTotalOutstanding().compareTo(new BigDecimal("30000.00")));

        AgedPayablesResponse.SupplierAgingRow supp = response.suppliers().get(0);
        assertEquals(0, supp.days91To180().compareTo(new BigDecimal("12000.00")));
        assertEquals(0, supp.over180Amount().compareTo(new BigDecimal("18000.00")));
        assertEquals(1L, supp.over180BillCount());
        assertEquals(2, supp.bills().size());

        AgedPayablesResponse.AgedBillItem bill180 = supp.bills().stream()
                .filter(b -> "PINV-180".equals(b.invoiceNumber())).findFirst().orElseThrow();
        assertEquals("91-180", bill180.agingBucket());
        assertFalse(bill180.over180Days());

        AgedPayablesResponse.AgedBillItem bill181 = supp.bills().stream()
                .filter(b -> "PINV-181".equals(b.invoiceNumber())).findFirst().orElseThrow();
        assertEquals("180+", bill181.agingBucket());
        assertTrue(bill181.over180Days());
    }

    @Test
    @DisplayName("generateAgedReceivables with branchId applies a branch_id filter")
    void generateAgedReceivables_branchFiltered() {
        Map<String, Object> comp = new HashMap<>();
        comp.put("company_name", "Himalayan Tech Pvt Ltd");
        comp.put("pan_number", "600123456");
        when(jdbc.queryForList(contains("FROM companies WHERE id = ? AND tenant_id = ?"), eq(companyId), eq(tenantId)))
                .thenReturn(List.of(comp));
        when(jdbc.queryForList(contains("branch_id"), any(Object[].class)))
                .thenReturn(new ArrayList<>());

        agedReportService.generateAgedReceivables(tenantId, companyId, asOfDate, 7L);

        verify(jdbc).queryForList(contains("branch_id"), any(Object[].class));
    }

    @Test
    @DisplayName("AR and AP aging include NULL/0 branch rows for Head Office and strictly filter non-HO branches")
    void agedReceivablesAndPayables_headOfficeIncludesNullAndZeroWhileNonHoIsStrict() {
        com.erp.platform.business.context.BusinessContextAccessor context =
                org.mockito.Mockito.mock(com.erp.platform.business.context.BusinessContextAccessor.class);
        agedReportService.setContext(context);

        Long hoBranchId = 1L;
        Long jnkBranchId = 2L;
        when(context.isHeadOfficeBranch(tenantId, companyId, hoBranchId)).thenReturn(true);
        when(context.isHeadOfficeBranch(tenantId, companyId, jnkBranchId)).thenReturn(false);

        when(jdbc.queryForList(contains("FROM companies"), eq(companyId), eq(tenantId)))
                .thenReturn(List.of(Map.of("company_name", "Himalayan Tech", "pan_number", "600123456")));
        when(jdbc.queryForList(contains("FROM sales_invoices"), any(Object[].class)))
                .thenReturn(List.of(createInvoiceRow(101L, "INV-NULL", "2024-07-01", "2024-07-15",
                        1L, "C1", "Cust", "300111222", new BigDecimal("100.00"))));
        when(jdbc.queryForList(contains("FROM purchase_invoices"), any(Object[].class)))
                .thenReturn(List.of(createBillRow(201L, "PINV-NULL", "2024-07-01", "2024-07-15",
                        2L, "S1", "Supp", "400111222", new BigDecimal("200.00"))));

        AgedReceivablesResponse hoAr = agedReportService.generateAgedReceivables(tenantId, companyId, asOfDate, hoBranchId);
        AgedPayablesResponse hoAp = agedReportService.generateAgedPayables(tenantId, companyId, asOfDate, hoBranchId);
        assertEquals(0, hoAr.grandTotalOutstanding().compareTo(new BigDecimal("100.00")));
        assertEquals(0, hoAp.grandTotalOutstanding().compareTo(new BigDecimal("200.00")));

        verify(jdbc).queryForList(contains("(si.branch_id = ? OR si.branch_id IS NULL OR si.branch_id = 0)"),
                eq(tenantId), eq(companyId), any(Date.class), eq(hoBranchId));
        verify(jdbc).queryForList(contains("(pi.branch_id = ? OR pi.branch_id IS NULL OR pi.branch_id = 0)"),
                eq(tenantId), eq(companyId), any(Date.class), eq(hoBranchId));

        when(jdbc.queryForList(contains("FROM sales_invoices"), eq(tenantId), eq(companyId), any(Date.class), eq(jnkBranchId)))
                .thenReturn(List.of());
        when(jdbc.queryForList(contains("FROM purchase_invoices"), eq(tenantId), eq(companyId), any(Date.class), eq(jnkBranchId)))
                .thenReturn(List.of());

        AgedReceivablesResponse nonHoAr = agedReportService.generateAgedReceivables(tenantId, companyId, asOfDate, jnkBranchId);
        AgedPayablesResponse nonHoAp = agedReportService.generateAgedPayables(tenantId, companyId, asOfDate, jnkBranchId);
        assertEquals(0, nonHoAr.grandTotalOutstanding().compareTo(BigDecimal.ZERO));
        assertEquals(0, nonHoAp.grandTotalOutstanding().compareTo(BigDecimal.ZERO));
    }

    private Map<String, Object> createInvoiceRow(Long id, String invoiceNo, String invoiceDate, String dueDate,
                                                 Long customerId, String customerCode, String customerName,
                                                 String pan, BigDecimal balance) {
        Map<String, Object> r = new HashMap<>();
        r.put("id", id);
        r.put("invoice_number", invoiceNo);
        r.put("invoice_date", Date.valueOf(invoiceDate));
        r.put("invoice_date_np", "2081-04-10");
        r.put("due_date", Date.valueOf(dueDate));
        r.put("customer_id", customerId);
        r.put("customer_code", customerCode);
        r.put("customer_name", customerName);
        r.put("customer_pan_number", pan);
        r.put("phone", "9841000000");
        r.put("total_amount", balance);
        r.put("paid_amount", BigDecimal.ZERO);
        r.put("balance_amount", balance);
        return r;
    }

    private Map<String, Object> createBillRow(Long id, String invoiceNo, String invoiceDate, String dueDate,
                                              Long supplierId, String supplierCode, String supplierName,
                                              String pan, BigDecimal balance) {
        return createBillRowWithStatus(id, invoiceNo, invoiceDate, dueDate, supplierId, supplierCode, supplierName, pan, balance, null);
    }

    private Map<String, Object> createBillRowWithStatus(Long id, String invoiceNo, String invoiceDate, String dueDate,
                                                        Long supplierId, String supplierCode, String supplierName,
                                                        String pan, BigDecimal balance, String status) {
        Map<String, Object> r = new HashMap<>();
        r.put("id", id);
        r.put("invoice_number", invoiceNo);
        r.put("invoice_date", Date.valueOf(invoiceDate));
        r.put("due_date", Date.valueOf(dueDate));
        r.put("supplier_id", supplierId);
        r.put("supplier_code", supplierCode);
        r.put("supplier_name", supplierName);
        r.put("supplier_tax_id", pan);
        r.put("total_amount", balance);
        r.put("paid_amount", BigDecimal.ZERO);
        r.put("balance_amount", balance);
        if (status != null) {
            r.put("status", status);
        }
        return r;
    }
}

