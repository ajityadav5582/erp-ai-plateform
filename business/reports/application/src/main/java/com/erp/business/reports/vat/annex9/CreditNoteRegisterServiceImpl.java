package com.erp.business.reports.vat.annex9;

import com.erp.platform.common.nepali.date.NepaliDate;
import com.erp.platform.common.nepali.date.NepaliDateConverter;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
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
public class CreditNoteRegisterServiceImpl implements CreditNoteRegisterService {

    private final JdbcTemplate jdbc;

    private static final int MONEY_SCALE = 2;
    private static final BigDecimal ZERO = BigDecimal.ZERO.setScale(MONEY_SCALE, RoundingMode.HALF_UP);

    private static final String[] NEPALI_MONTH_NAMES = {
            "", "बैशाख (Baisakh)", "जेठ (Jestha)", "असार (Ashadh)", "साउन (Shrawan)",
            "भदौ (Bhadra)", "असोज (Ashwin)", "कात्तिक (Kartik)", "मंसिर (Mangsir)",
            "पुस (Poush)", "माघ (Magh)", "फागुन (Falgun)", "चैत (Chaitra)"
    };

    @Override
    public Annex9CreditNoteResponse generateReport(Long tenantId, Long companyId, Long fiscalYearId, Integer nepaliMonth) {
        return generateReport(tenantId, companyId, fiscalYearId, nepaliMonth, null);
    }

    @Override
    public Annex9CreditNoteResponse generateReport(Long tenantId, Long companyId, Long fiscalYearId, Integer nepaliMonth, Long branchId) {
        String companyName = "Company";
        String companyPan = "—";
        try {
            List<Map<String, Object>> comp = jdbc.queryForList(
                    "SELECT company_name, pan_number FROM companies WHERE company_id = ? AND tenant_id = ?",
                    companyId, tenantId);
            if (!comp.isEmpty()) {
                companyName = str(comp.get(0).get("company_name"));
                companyPan = str(comp.get(0).get("pan_number"));
            }
        } catch (Exception e) {
            log.warn("Could not load company info for Annex 9: {}", e.getMessage());
        }

        String fiscalYearCode = "All";
        if (fiscalYearId != null) {
            try {
                List<Map<String, Object>> fy = jdbc.queryForList(
                        "SELECT code FROM company_fiscal_years WHERE id = ? AND company_id = ? AND tenant_id = ?",
                        fiscalYearId, companyId, tenantId);
                if (!fy.isEmpty()) {
                    fiscalYearCode = str(fy.get(0).get("code"));
                }
            } catch (Exception ignored) {}
        }

        // 1. Fetch Wholesale Sales Returns (B2B Credit Notes)
        BigDecimal totalTaxable = ZERO;
        BigDecimal totalExempt = ZERO;
        BigDecimal totalVat = ZERO;
        BigDecimal grandTotal = ZERO;

        List<Annex9CreditNoteResponse.CreditNoteRow> entries = new ArrayList<>();

        try {
            StringBuilder sql = new StringBuilder("""
                SELECT sr.id, sr.credit_note_number, sr.return_date, sr.return_date_np,
                       sr.invoice_number, sr.customer_name, sr.customer_pan_number,
                       sr.subtotal_amount, sr.vat_amount, sr.total_amount, sr.reason, sr.status,
                       srl.item_name, srl.quantity, srl.uom_code, srl.vat_type, srl.unit_price, srl.line_amount
                FROM sales_returns sr
                LEFT JOIN sales_return_lines srl ON sr.id = srl.sales_return_id
                WHERE sr.tenant_id = ? AND sr.company_id = ? AND sr.status != 'CANCELLED'
            """);

            List<Object> params = new ArrayList<>();
            params.add(tenantId);
            params.add(companyId);

            if (fiscalYearId != null) {
                sql.append(" AND sr.fiscal_year_id = ?");
                params.add(fiscalYearId);
            }

            if (branchId != null) {
                sql.append(" AND sr.branch_id = ?");
                params.add(branchId);
            }

            sql.append(" ORDER BY sr.return_date ASC, sr.id ASC, srl.line_number ASC");

            List<Map<String, Object>> rows = jdbc.queryForList(sql.toString(), params.toArray());

            for (Map<String, Object> r : rows) {
                LocalDate returnDate = toLocalDate(r.get("return_date"));
                String returnDateNp = str(r.get("return_date_np"));

                if (returnDate != null && (returnDateNp == null || returnDateNp.isBlank())) {
                    try {
                        returnDateNp = NepaliDateConverter.format(returnDate);
                    } catch (Exception ignored) {}
                }

                // Month filtering if specified
                if (nepaliMonth != null && nepaliMonth >= 1 && nepaliMonth <= 12 && returnDate != null) {
                    try {
                        NepaliDate nd = NepaliDateConverter.fromAd(returnDate);
                        if (nd.month() != nepaliMonth) {
                            continue;
                        }
                    } catch (Exception e) {
                        continue;
                    }
                }

                BigDecimal lineQty = bd(r.get("quantity"));
                BigDecimal linePrice = bd(r.get("unit_price"));
                String vatType = str(r.get("vat_type"));

                BigDecimal lineTaxable = ZERO;
                BigDecimal lineExempt = ZERO;
                BigDecimal lineVat = ZERO;
                BigDecimal lineTotal = ZERO;

                BigDecimal docVat = bd(r.get("vat_amount"));
                boolean isTaxable = "TAXABLE".equalsIgnoreCase(vatType) || (vatType == null && docVat.signum() > 0);
                if (!isTaxable) {
                    lineExempt = lineQty.multiply(linePrice).setScale(MONEY_SCALE, RoundingMode.HALF_UP);
                    lineTotal = lineExempt;
                } else {
                    lineTaxable = lineQty.multiply(linePrice).setScale(MONEY_SCALE, RoundingMode.HALF_UP);
                    lineVat = lineTaxable.multiply(new BigDecimal("0.13")).setScale(MONEY_SCALE, RoundingMode.HALF_UP);
                    lineTotal = lineTaxable.add(lineVat);
                }

                // Fallback to aggregate document amounts if line items are empty
                if (lineTotal.signum() == 0) {
                    lineTaxable = bd(r.get("subtotal_amount")).setScale(MONEY_SCALE, RoundingMode.HALF_UP);
                    lineVat = bd(r.get("vat_amount")).setScale(MONEY_SCALE, RoundingMode.HALF_UP);
                    lineTotal = bd(r.get("total_amount")).setScale(MONEY_SCALE, RoundingMode.HALF_UP);
                    if (lineTotal.signum() == 0) {
                        lineTotal = lineTaxable.add(lineVat);
                    }
                }

                totalTaxable = totalTaxable.add(lineTaxable);
                totalExempt = totalExempt.add(lineExempt);
                totalVat = totalVat.add(lineVat);
                grandTotal = grandTotal.add(lineTotal);

                Number rowId = r.get("id") instanceof Number n ? n : null;
                entries.add(new Annex9CreditNoteResponse.CreditNoteRow(
                        rowId != null ? rowId.longValue() : null,
                    str(r.get("credit_note_number")),
                    returnDate,
                    returnDateNp,
                    str(r.get("invoice_number")),
                    str(r.get("customer_name")),
                    str(r.get("customer_pan_number")),
                    r.get("item_name") != null ? str(r.get("item_name")) : "Sales Return",
                    str(r.get("uom_code")),
                    lineQty,
                    lineTaxable,
                    lineExempt,
                    lineVat,
                    lineTotal,
                    str(r.get("reason")),
                    str(r.get("status")),
                    "WHOLESALE"
            ));
        }
    } catch (Exception e) {
        log.error("Failed to query sales returns for Annex 9: {}", e.getMessage(), e);
    }

        // 2. Fetch POS Retail Returns
        try {
            StringBuilder posSql = new StringBuilder("""
                SELECT pt.id, pt.transaction_number, pt.tax_invoice_number, pt.transaction_date,
                       pt.customer_name, pt.customer_pan, pt.taxable_amount, pt.tax_free_amount,
                       pt.tax_amount, pt.total_amount, pt.notes, pt.status
                FROM pos_transactions pt
                WHERE pt.tenant_id = ? AND pt.company_id = ? AND pt.status != 'CANCELLED'
                  AND (pt.transaction_type = 'RETURN' OR pt.total_amount < 0)
            """);

            List<Object> posParams = new ArrayList<>();
            posParams.add(tenantId);
            posParams.add(companyId);

            if (fiscalYearId != null) {
                posSql.append(" AND pt.fiscal_year_id = ?");
                posParams.add(fiscalYearId);
            }

            if (branchId != null) {
                posSql.append(" AND pt.branch_id = ?");
                posParams.add(branchId);
            }

            posSql.append(" ORDER BY pt.transaction_date ASC, pt.id ASC");

            List<Map<String, Object>> posRows = jdbc.queryForList(posSql.toString(), posParams.toArray());
            for (Map<String, Object> pr : posRows) {
                LocalDate txDate = toLocalDate(pr.get("transaction_date"));
                String txDateNp = "";
                if (txDate != null) {
                    try {
                        txDateNp = NepaliDateConverter.format(txDate);
                    } catch (Exception ignored) {}
                }

                if (nepaliMonth != null && nepaliMonth >= 1 && nepaliMonth <= 12 && txDate != null) {
                    try {
                        NepaliDate nd = NepaliDateConverter.fromAd(txDate);
                        if (nd.month() != nepaliMonth) {
                            continue;
                        }
                    } catch (Exception e) {
                        continue;
                    }
                }

                BigDecimal taxable = bd(pr.get("taxable_amount")).abs().setScale(MONEY_SCALE, RoundingMode.HALF_UP);
                BigDecimal exempt = bd(pr.get("tax_free_amount")).abs().setScale(MONEY_SCALE, RoundingMode.HALF_UP);
                BigDecimal vat = bd(pr.get("tax_amount")).abs().setScale(MONEY_SCALE, RoundingMode.HALF_UP);
                BigDecimal total = bd(pr.get("total_amount")).abs().setScale(MONEY_SCALE, RoundingMode.HALF_UP);

                totalTaxable = totalTaxable.add(taxable);
                totalExempt = totalExempt.add(exempt);
                totalVat = totalVat.add(vat);
                grandTotal = grandTotal.add(total);

                String docNo = str(pr.get("tax_invoice_number"));
                if (docNo == null || docNo.isBlank()) {
                    docNo = str(pr.get("transaction_number"));
                }

                Number posRowId = pr.get("id") instanceof Number n ? n : null;
                entries.add(new Annex9CreditNoteResponse.CreditNoteRow(
                        posRowId != null ? posRowId.longValue() : null,
                        "CN-POS-" + docNo,
                        txDate,
                        txDateNp,
                        docNo,
                        pr.get("customer_name") != null ? str(pr.get("customer_name")) : "Retail Customer",
                        str(pr.get("customer_pan")),
                        "Retail POS Return Goods",
                        "PCS",
                        BigDecimal.ONE,
                        taxable,
                        exempt,
                        vat,
                        total,
                        pr.get("notes") != null ? str(pr.get("notes")) : "POS Customer Refund",
                        str(pr.get("status")),
                        "POS"
                ));
            }
        } catch (Exception ex) {
            log.debug("No POS transactions table or POS return queries failed: {}", ex.getMessage());
        }

        String monthName = (nepaliMonth != null && nepaliMonth >= 1 && nepaliMonth <= 12)
                ? NEPALI_MONTH_NAMES[nepaliMonth]
                : "वर्षभरि (Full Year)";

        return new Annex9CreditNoteResponse(
                companyName,
                companyPan,
                fiscalYearCode,
                nepaliMonth != null ? nepaliMonth : 0,
                monthName,
                null,
                null,
                entries,
                totalTaxable.setScale(MONEY_SCALE, RoundingMode.HALF_UP),
                totalExempt.setScale(MONEY_SCALE, RoundingMode.HALF_UP),
                totalVat.setScale(MONEY_SCALE, RoundingMode.HALF_UP),
                grandTotal.setScale(MONEY_SCALE, RoundingMode.HALF_UP),
                entries.size()
        );
    }

    private String str(Object o) {
        return o == null ? "" : o.toString();
    }

    private BigDecimal bd(Object o) {
        if (o == null) return ZERO;
        if (o instanceof BigDecimal b) return b;
        if (o instanceof Number n) return BigDecimal.valueOf(n.doubleValue());
        try {
            return new BigDecimal(o.toString());
        } catch (Exception ignored) {
            return ZERO;
        }
    }

    private LocalDate toLocalDate(Object o) {
        if (o == null) return null;
        if (o instanceof LocalDate ld) return ld;
        if (o instanceof Date d) return d.toLocalDate();
        if (o instanceof java.sql.Timestamp ts) return ts.toLocalDateTime().toLocalDate();
        try {
            return LocalDate.parse(o.toString());
        } catch (Exception ignored) {
            return null;
        }
    }
}

