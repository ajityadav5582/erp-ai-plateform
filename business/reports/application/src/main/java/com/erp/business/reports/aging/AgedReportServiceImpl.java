package com.erp.business.reports.aging;

import com.erp.platform.business.context.BusinessContextAccessor;
import com.erp.platform.common.nepali.date.NepaliDateConverter;
import com.erp.platform.common.tenancy.BranchContext;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.sql.Date;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Service
@Slf4j
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class AgedReportServiceImpl implements AgedReportService {

    private final JdbcTemplate jdbc;

    @Autowired(required = false)
    private BusinessContextAccessor context;

    public void setContext(BusinessContextAccessor context) {
        this.context = context;
    }

    private static final int MONEY_SCALE = 2;
    private static final BigDecimal ZERO = BigDecimal.ZERO.setScale(MONEY_SCALE, RoundingMode.HALF_UP);
    private static final ZoneId NEPAL_ZONE = ZoneId.of("Asia/Kathmandu");

    @Override
    public AgedReceivablesResponse generateAgedReceivables(Long tenantId, Long companyId, LocalDate asOfDate) {
        return generateAgedReceivables(tenantId, companyId, asOfDate, null);
    }

    @Override
    public AgedReceivablesResponse generateAgedReceivables(Long tenantId, Long companyId, LocalDate asOfDate, Long branchId) {
        LocalDate effectiveAsOf = asOfDate != null ? asOfDate : LocalDate.now();
        String asOfNp = safeBsDate(effectiveAsOf);

        String companyName = "Company";
        String companyPan = "—";
        List<Map<String, Object>> comp = jdbc.queryForList(
                "SELECT company_name, pan_number FROM companies WHERE id = ? AND tenant_id = ?",
                companyId, tenantId);
        if (!comp.isEmpty()) {
            companyName = str(comp.get(0).get("company_name"));
            String rawPan = str(comp.get(0).get("pan_number"));
            if (!rawPan.isEmpty()) {
                companyPan = rawPan;
            }
        }

        StringBuilder sql = new StringBuilder("""
            SELECT
                si.id,
                si.invoice_number,
                si.invoice_date,
                si.invoice_date_np,
                si.due_date,
                si.customer_id,
                si.customer_code,
                si.customer_name,
                si.customer_pan_number,
                c.phone,
                si.total_amount,
                si.paid_amount,
                si.balance_amount
            FROM sales_invoices si
            LEFT JOIN customers c ON c.id = si.customer_id AND c.tenant_id = si.tenant_id
            WHERE si.tenant_id = ?
              AND si.company_id = ?
              AND si.status NOT IN ('CANCELLED', 'DRAFT')
              AND si.balance_amount > 0
              AND si.invoice_date <= ?
        """);

        List<Object> params = new ArrayList<>();
        params.add(tenantId);
        params.add(companyId);
        params.add(Date.valueOf(effectiveAsOf));
        if (branchId != null) {
            boolean includeNullBranch = isHeadOfficeBranch(tenantId, companyId, branchId);
            sql.append(includeNullBranch
                    ? " AND (si.branch_id = ? OR si.branch_id IS NULL OR si.branch_id = 0)"
                    : " AND si.branch_id = ?");
            params.add(branchId);
        }
        sql.append(" ORDER BY si.customer_name ASC, si.invoice_date ASC");

        List<Map<String, Object>> rows = jdbc.queryForList(sql.toString(), params.toArray());

        // Group by Customer ID (or fallback to customer name)
        Map<String, CustomerGroupAccumulator> customerGroups = new LinkedHashMap<>();

        BigDecimal totalCurrent = ZERO;
        BigDecimal total1To30 = ZERO;
        BigDecimal total31To60 = ZERO;
        BigDecimal total61To90 = ZERO;
        BigDecimal totalOver90 = ZERO;
        BigDecimal grandTotal = ZERO;

        for (Map<String, Object> r : rows) {
            Long customerId = r.get("customer_id") != null ? ((Number) r.get("customer_id")).longValue() : null;
            String customerCode = str(r.get("customer_code"));
            String custName = str(r.get("customer_name"));
            String customerPan = str(r.get("customer_pan_number"));
            String phone = str(r.get("phone"));

            String groupKey = (customerId != null ? customerId.toString() : custName);
            CustomerGroupAccumulator group = customerGroups.computeIfAbsent(
                    groupKey,
                    k -> new CustomerGroupAccumulator(customerId, customerCode, custName, customerPan, phone)
            );

            Long invoiceId = ((Number) r.get("id")).longValue();
            String invoiceNumber = str(r.get("invoice_number"));
            LocalDate invoiceDate = toLocalDate(r.get("invoice_date"));
            String invoiceDateNp = str(r.get("invoice_date_np"));
            LocalDate dueDate = toLocalDate(r.get("due_date"));
            BigDecimal totalAmt = toMoney(r.get("total_amount"));
            BigDecimal paidAmt = toMoney(r.get("paid_amount"));
            BigDecimal balanceAmt = toMoney(r.get("balance_amount"));

            LocalDate comparisonDate = (dueDate != null) ? dueDate : invoiceDate;
            long daysOverdue = ChronoUnit.DAYS.between(comparisonDate, effectiveAsOf);

            String bucket;
            if (daysOverdue <= 0) {
                bucket = "CURRENT";
                group.current = group.current.add(balanceAmt);
                totalCurrent = totalCurrent.add(balanceAmt);
            } else if (daysOverdue <= 30) {
                bucket = "1-30";
                group.days1To30 = group.days1To30.add(balanceAmt);
                total1To30 = total1To30.add(balanceAmt);
            } else if (daysOverdue <= 60) {
                bucket = "31-60";
                group.days31To60 = group.days31To60.add(balanceAmt);
                total31To60 = total31To60.add(balanceAmt);
            } else if (daysOverdue <= 90) {
                bucket = "61-90";
                group.days61To90 = group.days61To90.add(balanceAmt);
                total61To90 = total61To90.add(balanceAmt);
            } else {
                bucket = "90+";
                group.daysOver90 = group.daysOver90.add(balanceAmt);
                totalOver90 = totalOver90.add(balanceAmt);
            }

            group.totalOutstanding = group.totalOutstanding.add(balanceAmt);
            grandTotal = grandTotal.add(balanceAmt);

            group.invoices.add(new AgedReceivablesResponse.AgedInvoiceItem(
                    invoiceId, invoiceNumber, invoiceDate, invoiceDateNp,
                    dueDate, Math.max(0, daysOverdue),
                    totalAmt, paidAmt, balanceAmt, bucket
            ));
        }

        List<AgedReceivablesResponse.CustomerAgingRow> customerRows = customerGroups.values().stream()
                .map(CustomerGroupAccumulator::toRow)
                .toList();

        return new AgedReceivablesResponse(
                companyName, companyPan, effectiveAsOf, asOfNp,
                totalCurrent, total1To30, total31To60, total61To90, totalOver90,
                grandTotal, customerRows
        );
    }

    @Override
    public AgedPayablesResponse generateAgedPayables(Long tenantId, Long companyId, LocalDate asOfDate) {
        return generateAgedPayables(tenantId, companyId, asOfDate, null);
    }

    @Override
    public AgedPayablesResponse generateAgedPayables(Long tenantId, Long companyId, LocalDate asOfDate, Long branchId) {
        LocalDate effectiveAsOf = asOfDate != null ? asOfDate : LocalDate.now(NEPAL_ZONE);
        String asOfNp = safeBsDate(effectiveAsOf);

        String companyName = "Company";
        String companyPan = "—";
        List<Map<String, Object>> comp = jdbc.queryForList(
                "SELECT company_name, pan_number FROM companies WHERE id = ? AND tenant_id = ?",
                companyId, tenantId);
        if (!comp.isEmpty()) {
            companyName = str(comp.get(0).get("company_name"));
            String rawPan = str(comp.get(0).get("pan_number"));
            if (!rawPan.isEmpty()) {
                companyPan = rawPan;
            }
        }

        StringBuilder sql = new StringBuilder("""
            SELECT
                pi.id,
                pi.invoice_number,
                pi.invoice_date,
                pi.due_date,
                pi.status,
                pi.supplier_id,
                pi.supplier_code,
                pi.supplier_name,
                pi.supplier_tax_id,
                pi.total_amount,
                pi.paid_amount,
                pi.balance_amount
            FROM purchase_invoices pi
            WHERE pi.tenant_id = ?
              AND pi.company_id = ?
              AND pi.status NOT IN ('CANCELLED', 'PAID')
              AND pi.balance_amount > 0
              AND pi.invoice_date <= ?
        """);

        List<Object> params = new ArrayList<>();
        params.add(tenantId);
        params.add(companyId);
        params.add(Date.valueOf(effectiveAsOf));
        if (branchId != null) {
            boolean includeNullBranch = isHeadOfficeBranch(tenantId, companyId, branchId);
            sql.append(includeNullBranch
                    ? " AND (pi.branch_id = ? OR pi.branch_id IS NULL OR pi.branch_id = 0)"
                    : " AND pi.branch_id = ?");
            params.add(branchId);
        }
        sql.append(" ORDER BY pi.supplier_name ASC, pi.invoice_date ASC");

        List<Map<String, Object>> rows = jdbc.queryForList(sql.toString(), params.toArray());

        // Group by Supplier ID (or fallback to supplier name)
        Map<String, SupplierGroupAccumulator> supplierGroups = new LinkedHashMap<>();

        BigDecimal totalCurrent = ZERO;
        BigDecimal total1To30 = ZERO;
        BigDecimal total31To60 = ZERO;
        BigDecimal total61To90 = ZERO;
        BigDecimal totalOver90 = ZERO;
        BigDecimal total91To180 = ZERO;
        BigDecimal totalOver180 = ZERO;
        long totalOver180BillCount = 0L;
        BigDecimal grandTotal = ZERO;

        for (Map<String, Object> r : rows) {
            String status = str(r.get("status"));
            if ("CANCELLED".equalsIgnoreCase(status) || "PAID".equalsIgnoreCase(status)) {
                continue;
            }
            BigDecimal balanceAmt = toMoney(r.get("balance_amount"));
            if (balanceAmt.signum() <= 0) {
                continue;
            }

            Long supplierId = r.get("supplier_id") != null ? ((Number) r.get("supplier_id")).longValue() : null;
            String supplierCode = str(r.get("supplier_code"));
            String suppName = str(r.get("supplier_name"));
            String supplierTaxId = str(r.get("supplier_tax_id"));

            String groupKey = (supplierId != null ? supplierId.toString() : suppName);
            SupplierGroupAccumulator group = supplierGroups.computeIfAbsent(
                    groupKey,
                    k -> new SupplierGroupAccumulator(supplierId, supplierCode, suppName, supplierTaxId)
            );

            Long invoiceId = ((Number) r.get("id")).longValue();
            String invoiceNumber = str(r.get("invoice_number"));
            LocalDate invoiceDate = toLocalDate(r.get("invoice_date"));
            LocalDate dueDate = toLocalDate(r.get("due_date"));
            BigDecimal totalAmt = toMoney(r.get("total_amount"));
            BigDecimal paidAmt = toMoney(r.get("paid_amount"));

            LocalDate comparisonDate = (dueDate != null) ? dueDate : invoiceDate;
            long daysOverdue = ChronoUnit.DAYS.between(comparisonDate, effectiveAsOf);

            String bucket;
            boolean isOver180 = false;
            if (daysOverdue <= 0) {
                bucket = "CURRENT";
                group.current = group.current.add(balanceAmt);
                totalCurrent = totalCurrent.add(balanceAmt);
            } else if (daysOverdue <= 30) {
                bucket = "1-30";
                group.days1To30 = group.days1To30.add(balanceAmt);
                total1To30 = total1To30.add(balanceAmt);
            } else if (daysOverdue <= 60) {
                bucket = "31-60";
                group.days31To60 = group.days31To60.add(balanceAmt);
                total31To60 = total31To60.add(balanceAmt);
            } else if (daysOverdue <= 90) {
                bucket = "61-90";
                group.days61To90 = group.days61To90.add(balanceAmt);
                total61To90 = total61To90.add(balanceAmt);
            } else if (daysOverdue <= 180) {
                bucket = "91-180";
                group.days91To180 = group.days91To180.add(balanceAmt);
                group.daysOver90 = group.daysOver90.add(balanceAmt);
                total91To180 = total91To180.add(balanceAmt);
                totalOver90 = totalOver90.add(balanceAmt);
            } else {
                bucket = "180+";
                isOver180 = true;
                group.over180Amount = group.over180Amount.add(balanceAmt);
                group.over180BillCount += 1;
                group.daysOver90 = group.daysOver90.add(balanceAmt);
                totalOver180 = totalOver180.add(balanceAmt);
                totalOver180BillCount += 1;
                totalOver90 = totalOver90.add(balanceAmt);
            }

            group.totalOutstanding = group.totalOutstanding.add(balanceAmt);
            grandTotal = grandTotal.add(balanceAmt);

            group.bills.add(new AgedPayablesResponse.AgedBillItem(
                    invoiceId, invoiceNumber, invoiceDate,
                    dueDate, Math.max(0, daysOverdue),
                    totalAmt, paidAmt, balanceAmt, bucket, isOver180
            ));
        }

        List<AgedPayablesResponse.SupplierAgingRow> supplierRows = supplierGroups.values().stream()
                .map(SupplierGroupAccumulator::toRow)
                .toList();

        return new AgedPayablesResponse(
                companyName, companyPan, effectiveAsOf, asOfNp,
                totalCurrent, total1To30, total31To60, total61To90, totalOver90,
                total91To180, totalOver180, totalOver180BillCount,
                grandTotal, supplierRows
        );
    }

    private static class CustomerGroupAccumulator {
        final Long customerId;
        final String customerCode;
        final String customerName;
        final String customerPan;
        final String phone;
        BigDecimal current = ZERO;
        BigDecimal days1To30 = ZERO;
        BigDecimal days31To60 = ZERO;
        BigDecimal days61To90 = ZERO;
        BigDecimal daysOver90 = ZERO;
        BigDecimal totalOutstanding = ZERO;
        final List<AgedReceivablesResponse.AgedInvoiceItem> invoices = new ArrayList<>();

        CustomerGroupAccumulator(Long customerId, String customerCode, String customerName, String customerPan, String phone) {
            this.customerId = customerId;
            this.customerCode = customerCode;
            this.customerName = customerName;
            this.customerPan = customerPan;
            this.phone = phone;
        }

        AgedReceivablesResponse.CustomerAgingRow toRow() {
            return new AgedReceivablesResponse.CustomerAgingRow(
                    customerId, customerCode, customerName, customerPan, phone,
                    current, days1To30, days31To60, days61To90, daysOver90,
                    totalOutstanding, invoices
            );
        }
    }

    private static class SupplierGroupAccumulator {
        final Long supplierId;
        final String supplierCode;
        final String supplierName;
        final String supplierTaxId;
        BigDecimal current = ZERO;
        BigDecimal days1To30 = ZERO;
        BigDecimal days31To60 = ZERO;
        BigDecimal days61To90 = ZERO;
        BigDecimal daysOver90 = ZERO;
        BigDecimal days91To180 = ZERO;
        BigDecimal over180Amount = ZERO;
        long over180BillCount = 0L;
        BigDecimal totalOutstanding = ZERO;
        final List<AgedPayablesResponse.AgedBillItem> bills = new ArrayList<>();

        SupplierGroupAccumulator(Long supplierId, String supplierCode, String supplierName, String supplierTaxId) {
            this.supplierId = supplierId;
            this.supplierCode = supplierCode;
            this.supplierName = supplierName;
            this.supplierTaxId = supplierTaxId;
        }

        AgedPayablesResponse.SupplierAgingRow toRow() {
            return new AgedPayablesResponse.SupplierAgingRow(
                    supplierId, supplierCode, supplierName, supplierTaxId,
                    current, days1To30, days31To60, days61To90, daysOver90,
                    days91To180, over180Amount, over180BillCount,
                    totalOutstanding, bills
            );
        }
    }

    private static String str(Object val) {
        return val != null ? val.toString().trim() : "";
    }

    private static LocalDate toLocalDate(Object val) {
        if (val == null) return null;
        if (val instanceof Date d) return d.toLocalDate();
        if (val instanceof LocalDate ld) return ld;
        try {
            return LocalDate.parse(val.toString());
        } catch (Exception e) {
            return null;
        }
    }

    private static BigDecimal toMoney(Object val) {
        if (val == null) return ZERO;
        if (val instanceof BigDecimal bd) return bd.setScale(MONEY_SCALE, RoundingMode.HALF_UP);
        if (val instanceof Number n) return BigDecimal.valueOf(n.doubleValue()).setScale(MONEY_SCALE, RoundingMode.HALF_UP);
        try {
            return new BigDecimal(val.toString()).setScale(MONEY_SCALE, RoundingMode.HALF_UP);
        } catch (Exception e) {
            return ZERO;
        }
    }

    private boolean isHeadOfficeBranch(Long tenantId, Long companyId, Long branchId) {
        if (branchId == null || branchId <= 0) {
            return false;
        }
        if (context != null) {
            return context.isHeadOfficeBranch(tenantId, companyId, branchId);
        }
        BranchContext.BranchSnapshot snapshot = BranchContext.getSnapshot();
        if (snapshot != null && snapshot.matchesScope(tenantId, companyId)) {
            if (snapshot.headOfficeBranchId() != null) {
                return branchId.equals(snapshot.headOfficeBranchId());
            }
            return branchId.equals(snapshot.selectedBranchId()) && snapshot.selectedHeadOffice();
        }
        return false;
    }

    private static String safeBsDate(LocalDate adDate) {
        if (adDate == null) return "";
        try {
            return NepaliDateConverter.format(adDate);
        } catch (Exception e) {
            return adDate.toString();
        }
    }
}
