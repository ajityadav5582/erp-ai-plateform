package com.erp.business.reports.vat.annex5;

import com.erp.platform.business.context.BusinessContextAccessor;
import com.erp.platform.common.nepali.date.NepaliDate;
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
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

@Service
@Slf4j
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class SalesBookServiceImpl implements SalesBookService {

    private final JdbcTemplate jdbc;

    @Autowired(required = false)
    private BusinessContextAccessor context;

    public void setContext(BusinessContextAccessor context) {
        this.context = context;
    }

    private static final int MONEY_SCALE = 2;
    private static final BigDecimal ZERO = BigDecimal.ZERO.setScale(MONEY_SCALE, RoundingMode.HALF_UP);

    private static final String[] NEPALI_MONTH_NAMES = {
            "", "बैशाख (Baisakh)", "जेठ (Jestha)", "असार (Ashadh)", "साउन (Shrawan)",
            "भदौ (Bhadra)", "असोज (Ashwin)", "कात्तिक (Kartik)", "मंसिर (Mangsir)",
            "पुस (Poush)", "माघ (Magh)", "फागुन (Falgun)", "चैत (Chaitra)"
    };

    @Override
    public Annex5SalesBookResponse generateReport(Long tenantId, Long companyId, Long fiscalYearId, Integer nepaliMonth) {
        return generateReport(tenantId, companyId, fiscalYearId, nepaliMonth, null);
    }

    @Override
    public Annex5SalesBookResponse generateReport(Long tenantId, Long companyId, Long fiscalYearId, Integer nepaliMonth, Long branchId) {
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

        String fiscalYearCode = "All";
        if (fiscalYearId != null) {
            List<Map<String, Object>> fy = jdbc.queryForList(
                    "SELECT code FROM company_fiscal_years WHERE id = ? AND company_id = ? AND tenant_id = ?",
                    fiscalYearId, companyId, tenantId);
            if (!fy.isEmpty()) {
                String code = str(fy.get(0).get("code"));
                if (!code.isEmpty()) {
                    fiscalYearCode = code;
                }
            }
        }

        boolean includeNullBranch = isHeadOfficeBranch(tenantId, companyId, branchId);

        List<Annex5SalesBookResponse.SalesBookRow> entries = new ArrayList<>();
        BigDecimal totalTaxable = ZERO;
        BigDecimal totalExempt = ZERO;
        BigDecimal totalZeroRated = ZERO;
        BigDecimal totalVat = ZERO;
        BigDecimal grandTotal = ZERO;

        // 1. Fetch Wholesale / B2B Sales Invoices
        try {
            StringBuilder sql = new StringBuilder("""
                SELECT si.id, si.invoice_number, si.invoice_date, si.invoice_date_np,
                       COALESCE(si.transaction_date, si.invoice_date) AS transaction_date,
                       COALESCE(si.transaction_date_np, si.invoice_date_np) AS transaction_date_np,
                       si.customer_name, si.customer_pan_number,
                       si.taxable_amount, si.exempt_amount, si.zero_rated_amount,
                       si.vat_amount, si.total_amount, si.status, si.branch_id
                FROM sales_invoices si
                WHERE si.tenant_id = ? AND si.company_id = ? AND si.status IN ('ISSUED', 'PARTIALLY_PAID', 'PAID')
            """);

            List<Object> params = new ArrayList<>();
            params.add(tenantId);
            params.add(companyId);

            if (fiscalYearId != null) {
                sql.append(" AND si.fiscal_year_id = ?");
                params.add(fiscalYearId);
            }
            if (branchId != null) {
                sql.append(includeNullBranch
                        ? " AND (si.branch_id = ? OR si.branch_id IS NULL)"
                        : " AND si.branch_id = ?");
                params.add(branchId);
            }

            sql.append(" ORDER BY si.invoice_date ASC, si.id ASC");

            List<Map<String, Object>> rows = jdbc.queryForList(sql.toString(), params.toArray());
            for (Map<String, Object> r : rows) {
                LocalDate invoiceDate = toLocalDate(r.get("invoice_date"));
                String invoiceDateNp = str(r.get("invoice_date_np"));
                if (invoiceDate != null && (invoiceDateNp == null || invoiceDateNp.isBlank())) {
                    try {
                        invoiceDateNp = NepaliDateConverter.format(invoiceDate);
                    } catch (Exception ignored) {}
                }
                LocalDate txDate = toLocalDate(r.get("transaction_date"));
                if (txDate == null) {
                    txDate = invoiceDate;
                }
                String txDateNp = str(r.get("transaction_date_np"));
                if (txDate != null && (txDateNp == null || txDateNp.isBlank())) {
                    try {
                        txDateNp = NepaliDateConverter.format(txDate);
                    } catch (Exception ignored) {}
                }

                if (nepaliMonth != null && nepaliMonth >= 1 && nepaliMonth <= 12 && invoiceDate != null) {
                    try {
                        NepaliDate nd = NepaliDateConverter.fromAd(invoiceDate);
                        if (nd.month() != nepaliMonth) continue;
                    } catch (Exception ignored) {
                        continue;
                    }
                }

                BigDecimal taxable = bd(r.get("taxable_amount")).setScale(MONEY_SCALE, RoundingMode.HALF_UP);
                BigDecimal exempt = bd(r.get("exempt_amount")).setScale(MONEY_SCALE, RoundingMode.HALF_UP);
                BigDecimal zeroRated = bd(r.get("zero_rated_amount")).setScale(MONEY_SCALE, RoundingMode.HALF_UP);
                BigDecimal vat = bd(r.get("vat_amount")).setScale(MONEY_SCALE, RoundingMode.HALF_UP);
                BigDecimal total = bd(r.get("total_amount")).setScale(MONEY_SCALE, RoundingMode.HALF_UP);

                totalTaxable = totalTaxable.add(taxable);
                totalExempt = totalExempt.add(exempt);
                totalZeroRated = totalZeroRated.add(zeroRated);
                totalVat = totalVat.add(vat);
                grandTotal = grandTotal.add(total);

                Long bId = r.get("branch_id") != null ? ((Number) r.get("branch_id")).longValue() : null;

                entries.add(new Annex5SalesBookResponse.SalesBookRow(
                        ((Number) r.get("id")).longValue(),
                        str(r.get("invoice_number")),
                        invoiceDate,
                        invoiceDateNp,
                        txDate,
                        txDateNp,
                        str(r.get("customer_name")),
                        str(r.get("customer_pan_number")),
                        taxable,
                        exempt,
                        zeroRated,
                        vat,
                        total,
                        "WHOLESALE",
                        str(r.get("status")),
                        bId
                ));
            }
        } catch (Exception e) {
            log.error("Failed to query sales invoices for Annex 5: {}", e.getMessage(), e);
        }

        // 2. Fetch Retail POS Transactions (excluding those converted to sales_invoices)
        try {
            StringBuilder posSql = new StringBuilder("""
                SELECT pt.id, pt.transaction_number, pt.transaction_date,
                       pt.transaction_date_np, pt.customer_name, pt.customer_pan_number,
                       pt.taxable_amount, pt.exempt_amount, pt.zero_rated_amount,
                       pt.vat_amount, pt.total_amount, pt.status, pt.branch_id
                FROM pos_transactions pt
                WHERE pt.tenant_id = ? AND pt.company_id = ? AND pt.status = 'COMPLETED'
                  AND pt.total_amount > 0
                  AND NOT EXISTS (SELECT 1 FROM sales_invoices si WHERE si.pos_transaction_id = pt.id)
            """);

            List<Object> posParams = new ArrayList<>();
            posParams.add(tenantId);
            posParams.add(companyId);

            if (fiscalYearId != null) {
                posSql.append(" AND pt.fiscal_year_id = ?");
                posParams.add(fiscalYearId);
            }
            if (branchId != null) {
                posSql.append(includeNullBranch
                        ? " AND (pt.branch_id = ? OR pt.branch_id IS NULL)"
                        : " AND pt.branch_id = ?");
                posParams.add(branchId);
            }

            posSql.append(" ORDER BY pt.transaction_date ASC, pt.id ASC");

            List<Map<String, Object>> posRows = jdbc.queryForList(posSql.toString(), posParams.toArray());
            for (Map<String, Object> r : posRows) {
                LocalDate txDate = toLocalDate(r.get("transaction_date"));
                String txDateNp = str(r.get("transaction_date_np"));
                if (txDate != null && (txDateNp == null || txDateNp.isBlank())) {
                    try {
                        txDateNp = NepaliDateConverter.format(txDate);
                    } catch (Exception ignored) {}
                }

                if (nepaliMonth != null && nepaliMonth >= 1 && nepaliMonth <= 12 && txDate != null) {
                    try {
                        NepaliDate nd = NepaliDateConverter.fromAd(txDate);
                        if (nd.month() != nepaliMonth) continue;
                    } catch (Exception ignored) {
                        continue;
                    }
                }

                String invNum = str(r.get("tax_invoice_number"));
                if (invNum == null || invNum.isBlank()) {
                    invNum = str(r.get("transaction_number"));
                }

                BigDecimal taxable = bd(r.get("taxable_amount")).setScale(MONEY_SCALE, RoundingMode.HALF_UP);
                BigDecimal exempt = bd(r.get("exempt_amount")).setScale(MONEY_SCALE, RoundingMode.HALF_UP);
                BigDecimal zeroRated = bd(r.get("zero_rated_amount")).setScale(MONEY_SCALE, RoundingMode.HALF_UP);
                BigDecimal vat = bd(r.get("vat_amount")).setScale(MONEY_SCALE, RoundingMode.HALF_UP);
                BigDecimal total = bd(r.get("total_amount")).setScale(MONEY_SCALE, RoundingMode.HALF_UP);

                totalTaxable = totalTaxable.add(taxable);
                totalExempt = totalExempt.add(exempt);
                totalZeroRated = totalZeroRated.add(zeroRated);
                totalVat = totalVat.add(vat);
                grandTotal = grandTotal.add(total);

                Long bId = r.get("branch_id") != null ? ((Number) r.get("branch_id")).longValue() : null;

                entries.add(new Annex5SalesBookResponse.SalesBookRow(
                        ((Number) r.get("id")).longValue(),
                        invNum,
                        txDate,
                        txDateNp,
                        txDate,
                        txDateNp,
                        str(r.get("customer_name")),
                        str(r.get("customer_pan_number")),
                        taxable,
                        exempt,
                        zeroRated,
                        vat,
                        total,
                        "POS",
                        str(r.get("status")),
                        bId
                ));
            }
        } catch (Exception e) {
            log.debug("No POS transactions found or table not present: {}", e.getMessage());
        }

        String monthName = (nepaliMonth != null && nepaliMonth >= 1 && nepaliMonth <= 12)
                ? NEPALI_MONTH_NAMES[nepaliMonth]
                : "All Months (सबै महिना)";

        return new Annex5SalesBookResponse(
                companyName,
                companyPan,
                fiscalYearCode,
                nepaliMonth != null ? nepaliMonth : 0,
                monthName,
                null,
                null,
                entries,
                totalTaxable,
                totalExempt,
                totalZeroRated,
                totalVat,
                grandTotal,
                entries.size()
        );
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

    private static String str(Object val) {
        return val != null ? val.toString().trim() : "";
    }

    private static BigDecimal bd(Object val) {
        if (val == null) return BigDecimal.ZERO;
        if (val instanceof BigDecimal b) return b;
        if (val instanceof Number n) return BigDecimal.valueOf(n.doubleValue());
        try {
            return new BigDecimal(val.toString().trim());
        } catch (Exception e) {
            return BigDecimal.ZERO;
        }
    }

    private static LocalDate toLocalDate(Object val) {
        if (val == null) return null;
        if (val instanceof LocalDate ld) return ld;
        if (val instanceof Date d) return d.toLocalDate();
        try {
            return LocalDate.parse(val.toString().trim().substring(0, 10));
        } catch (Exception e) {
            return null;
        }
    }
}

